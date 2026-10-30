package com.zhishiku.module.knowledge.service;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.knowledge.vo.*;
import com.zhishiku.module.knowledge.entity.KnowledgeEntry;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Database-backed Markdown vault. Only files listed in our manifest are reconciled. */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeVaultService implements ApplicationRunner {
    private final AppProperties properties;
    private final SkillMapper skills;
    private final CreatorMapper creators;
    private final TrackMapper tracks;
    private final VideoAnalysisMapper analyses;
    private final KnowledgeEntryStore entries;
    private final AtomicLong requested = new AtomicLong();
    private volatile State state;
    private volatile long syncedGeneration = -1;
    private volatile long lastCheck;

    private record State(Map<String, KnowledgeDetail> notes, KnowledgeSnapshot snapshot) { }
    private static final Pattern REFERENCES = Pattern.compile("\\[\\[([^]\\n]+)]]|(?<!!)\\[[^]\\n]*]\\(([^)\\n]+)\\)");
    private static final Pattern FENCED_CODE = Pattern.compile("(?ms)^\\s*(```|~~~).*?^\\s*\\1[^\\n]*$");

    @Override
    public void run(ApplicationArguments args) {
        try { refresh(); } catch (Exception e) { log.warn("知识库初次同步失败，稍后重试：{}", e.getMessage()); }
    }

    /** Do not publish uncommitted edits or make a successful model task depend on disk IO. */
    public void requestSync() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { requested.incrementAndGet(); }
            });
        } else requested.incrementAndGet();
    }

    @Scheduled(fixedDelay = 2000, initialDelay = 10000)
    public void reconcile() {
        if (requested.get() != syncedGeneration || System.currentTimeMillis() - lastCheck > 60000) {
            try { refresh(); } catch (Exception e) { log.warn("知识库 Markdown 同步失败：{}", e.getMessage()); }
        }
    }

    public KnowledgeSnapshot snapshot() { return current().snapshot(); }

    public KnowledgeDetail document(String key) {
        return BizException.notNull(current().notes().get(key), "文档不存在或已删除");
    }

    public Path vaultRoot() { return properties.dataPath().resolve("knowledge").normalize(); }

    public List<KnowledgeSearchResult> search(String query) {
        String normalized = Objects.requireNonNullElse(query, "").strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return List.of();
        List<String> terms = Arrays.asList(normalized.split("\\s+"));
        return current().notes().values().stream().filter(note -> {
            String text = (note.document().title() + " " + note.document().path() + " " + note.document().description()
                    + " " + String.join(" ", note.document().tags()) + " " + note.content()).toLowerCase(Locale.ROOT);
            return terms.stream().allMatch(text::contains);
        }).sorted(Comparator.comparingInt((KnowledgeDetail n) -> n.document().title().toLowerCase(Locale.ROOT).contains(normalized) ? 0 : 1)
                .thenComparing(n -> n.document().kind().equals("skill") ? 0 : 1))
                .limit(200).map(note -> {
                    String body = note.content().replaceAll("[#>*`\\[\\]]", "").replaceAll("\\s+", " ");
                    int position = Math.max(0, body.toLowerCase(Locale.ROOT).indexOf(terms.getFirst()) - 30);
                    return new KnowledgeSearchResult(note.document(), (position > 0 ? "…" : "")
                            + body.substring(position, Math.min(body.length(), position + 160)) + (body.length() > position + 160 ? "…" : ""));
                }).toList();
    }

    public byte[] exportZip() {
        State current = current();
        try (var bytes = new ByteArrayOutputStream(); var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (KnowledgeFolder folder : current.snapshot().folders()) { zip.putNextEntry(new ZipEntry(folder.path() + "/")); zip.closeEntry(); }
            for (KnowledgeDetail note : current.notes().values()) {
                zip.putNextEntry(new ZipEntry(note.document().path()));
                zip.write(note.markdown().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            return bytes.toByteArray();
        } catch (IOException e) { throw new IllegalStateException("导出知识库失败", e); }
    }

    private State current() {
        if (state == null || requested.get() != syncedGeneration) refresh();
        return state;
    }

    public synchronized KnowledgeSnapshot refresh() {
        long generation = requested.get();
        List<SkillVO> allSkills = skills.selectVaultSkills();
        List<CreatorVO> allCreators = creators.selectVaultCreators();
        List<KnowledgeAnalysis> reports = analyses.selectVaultReports();
        List<KnowledgeSource> sources = skills.selectVaultSources();
        List<KnowledgeEntry> savedEntries = entries.all();
        Map<String, KnowledgeEntry> saved = new HashMap<>(); savedEntries.forEach(e -> saved.put(e.getKey(), e));
        Map<String, Draft> drafts = new LinkedHashMap<>();
        Set<KnowledgeEdge> edges = new LinkedHashSet<>();
        Map<Long, String> trackPaths = new LinkedHashMap<>();
        Map<Long, String> creatorPaths = new LinkedHashMap<>();

        Draft root = new Draft("index", "index.md", "知识库索引", "index");
        root.description = "从赛道、博主与来源关系进入知识库";
        drafts.put(root.key, root);
        for (var track : tracks.selectAll()) {
            String folder = "赛道/" + segment(track.getName(), "t" + track.getId());
            trackPaths.put(track.getId(), folder);
            Draft note = new Draft("track-" + track.getId(), folder + "/index.md", track.getName(), "track");
            note.trackId = track.getId();
            note.description = Objects.requireNonNullElse(track.getDescription(), "");
            drafts.put(note.key, note);
        }
        String uncategorized = "未分类";
        trackPaths.put(null, uncategorized);
        for (CreatorVO creator : allCreators) {
            String parent = trackPaths.getOrDefault(creator.getTrackId(), uncategorized);
            ensureUncategorized(drafts, parent);
            String folder = parent + "/博主/" + segment(creator.getNickname(), "c" + creator.getId());
            creatorPaths.put(creator.getId(), folder);
            Draft note = new Draft("creator-" + creator.getId(), folder + "/index.md", creator.getNickname(), "creator");
            note.creatorId = creator.getId(); note.trackId = creator.getTrackId();
            note.description = Objects.requireNonNullElse(creator.getSignature(), "");
            note.updatedAt = time(creator.getUpdateTime());
            drafts.put(note.key, note);
            edges.add(new KnowledgeEdge(note.key, parent.equals(uncategorized) ? "track-unclassified" : "track-" + creator.getTrackId(), "belongs_to"));
        }
        Draft fusion = new Draft("fusion", "自由融合/index.md", "自由融合", "index");
        fusion.description = "跨博主、跨赛道组合生成的 Skill";
        drafts.put(fusion.key, fusion);

        for (KnowledgeAnalysis report : reports) {
            String folder = creatorPaths.get(report.getCreatorId());
            if (folder == null) { ensureUncategorized(drafts, uncategorized); folder = uncategorized; }
            Draft note = new Draft("analysis-" + report.getVideoId(), folder + "/视频分析/" + segment(report.getTitle(), "v" + report.getVideoId()) + ".md",
                    com.zhishiku.common.util.TitleUtils.displayTitle(report.getTitle()), "analysis");
            if (report.getTitle() != null && !report.getTitle().equals(note.title)) note.aliases = List.of(report.getTitle());
            note.videoId = report.getVideoId(); note.creatorId = report.getCreatorId();
            note.trackId = creatorTrack(allCreators, report.getCreatorId());
            note.description = Objects.requireNonNullElse(report.getSummary(), "");
            note.tags = tags(report.getTags()); note.updatedAt = time(report.getCreateTime());
            note.body = "# " + heading(note.title) + "\n\n> 视频分析材料 · 音频状态：" + audioLabel(report.getAudioStatus()) + "\n\n"
                    + Objects.requireNonNullElse(report.getContent(), "").strip();
            if (report.getTranscript() != null && !report.getTranscript().isBlank()) note.body += "\n\n## 已识别口播原文\n\n" + report.getTranscript();
            note.body += "\n\n## 原始作品\n\n[在抖音中查看](https://www.douyin.com/" + (Boolean.TRUE.equals(report.getImagePost()) ? "note/" : "video/") + report.getAwemeId() + ")\n";
            note.extra.put("audio_status", Objects.requireNonNullElse(report.getAudioStatus(), "legacy"));
            if (report.getAudioModelName() != null && !report.getAudioModelName().isBlank()) note.extra.put("audio_model", report.getAudioModelName());
            drafts.put(note.key, note);
            edges.add(new KnowledgeEdge(note.key, creatorPaths.containsKey(report.getCreatorId()) ? "creator-" + report.getCreatorId() : "track-unclassified", "belongs_to"));
        }
        for (SkillVO skill : allSkills) {
            String folder;
            String parent;
            if ("fusion".equals(skill.getScope())) { folder = "自由融合"; parent = "fusion"; }
            else if (creatorPaths.containsKey(skill.getCreatorId())) { folder = creatorPaths.get(skill.getCreatorId()) + "/Skills"; parent = "creator-" + skill.getCreatorId(); }
            else {
                String trackFolder = trackPaths.getOrDefault(skill.getTrackId(), uncategorized);
                ensureUncategorized(drafts, trackFolder);
                folder = trackFolder + "/赛道 Skills";
                parent = trackFolder.equals(uncategorized) ? "track-unclassified" : "track-" + skill.getTrackId();
            }
            Draft note = new Draft("skill-" + skill.getId(), folder + "/" + segment(skill.getName(), "s" + skill.getId()) + ".md", skill.getName(), "skill");
            note.skillId = skill.getId(); note.creatorId = skill.getCreatorId(); note.trackId = skill.getTrackId();
            note.scope = Objects.requireNonNullElse(skill.getScope(), "focused");
            note.description = Objects.requireNonNullElse(skill.getDescription(), ""); note.tags = tags(skill.getTags());
            note.updatedAt = time(skill.getUpdateTime()); note.editableContent = Objects.requireNonNullElse(skill.getContent(), "");
            note.body = note.editableContent.strip();
            if (!note.body.startsWith("# ")) note.body = "# " + heading(note.title) + "\n\n" + note.body;
            drafts.put(note.key, note);
            edges.add(new KnowledgeEdge(note.key, parent, "belongs_to"));
        }

        for (KnowledgeSource source : sources) {
            Draft note = drafts.get("skill-" + source.getSkillId());
            if (note == null) continue;
            String target = source.getSourceSkillId() != null ? "skill-" + source.getSourceSkillId() : "analysis-" + source.getVideoId();
            if (drafts.containsKey(target)) edges.add(new KnowledgeEdge(note.key, target, source.getSourceSkillId() != null ? "source_skill" : "source_video"));
        }
        for (KnowledgeEntry entry : savedEntries) if (entry.getKind().equals("note")) {
            Draft note = new Draft(entry.getKey(), entry.getPath(), entry.getTitle(), "note");
            note.body = Objects.requireNonNullElse(entry.getContent(), ""); drafts.put(note.key, note);
        }
        Map<String, String> canonicalPaths = new LinkedHashMap<>(); drafts.forEach((key, draft) -> canonicalPaths.put(key, draft.path));
        KnowledgePaths.Layout layout = KnowledgePaths.layout(canonicalPaths, savedEntries);
        for (Draft note : drafts.values()) {
            note.path = layout.documentPaths().get(note.key);
            KnowledgeEntry entry = saved.get(note.key);
            if (entry != null) {
                if (entry.getTitle() != null) note.title = entry.getTitle();
                if (entry.getDescription() != null) note.description = entry.getDescription();
                if (entry.getTags() != null) note.tags = tags(entry.getTags());
                if (entry.getUpdateTime() != null) note.updatedAt = time(entry.getUpdateTime());
            }
            if (note.kind.equals("analysis") || note.kind.equals("note")) {
                if (entry != null && entry.getContent() != null) note.body = entry.getContent();
                note.editableContent = note.body;
            } else if (!note.kind.equals("skill")) note.editableContent = entry != null ? Objects.requireNonNullElse(entry.getContent(), "") : "";
        }
        for (Draft note : drafts.values()) {
            if (note.kind.equals("skill")) {
                StringBuilder related = new StringBuilder("\n\n---\n\n## 来源与关联\n\n");
                for (KnowledgeEdge edge : edges) {
                    if (edge.source().equals(note.key)) {
                        Draft target = drafts.get(edge.target());
                        if (target != null) related.append("- ").append(relationLabel(edge.type())).append("：").append(link(note, target)).append('\n');
                    }
                }
                for (KnowledgeSource source : sources) {
                    if (Objects.equals(source.getSkillId(), note.skillId) && source.getSourceSkillId() != null
                            && !drafts.containsKey("skill-" + source.getSourceSkillId()))
                        related.append("- 来源 Skill：").append(heading(text(source.getSourceName(), "S" + source.getSourceSkillId()))).append("（上游已删除，蒸馏快照保留）\n");
                }
                note.body += related;
            }
        }
        for (Draft note : drafts.values()) {
            if (note.kind.equals("creator") || note.kind.equals("track") || note.key.equals("fusion")) {
                StringBuilder body = new StringBuilder("# " + heading(note.title) + "\n\n");
                if (!note.description.isBlank()) body.append(note.description).append("\n\n");
                List<Draft> children = edges.stream().filter(e -> e.type().equals("belongs_to") && e.target().equals(note.key))
                        .map(e -> drafts.get(e.source())).filter(Objects::nonNull).toList();
                for (String kind : List.of("creator", "skill", "analysis")) {
                    List<Draft> group = children.stream().filter(d -> d.kind.equals(kind)).toList();
                    if (group.isEmpty()) continue;
                    body.append("## ").append(kindLabel(kind)).append("（").append(group.size()).append("）\n\n");
                    group.forEach(child -> body.append("- ").append(link(note, child)).append(child.description.isBlank() ? "" : " — " + heading(child.description)).append('\n'));
                    body.append('\n');
                }
                if (children.isEmpty()) body.append("> 这里还没有文档。视频分析完成后，分析报告会自动归档；蒸馏完成后，Skill 会自动出现在对应目录。\n");
                body.append("\n[返回总索引](").append(relative(note.path, root.path)).append(")\n");
                note.body = body.toString();
            }
        }
        StringBuilder index = new StringBuilder("# 知识库索引\n\n从一条视频，到一套可以复用的方法。\n\n## 文档概览\n\n");
        index.append("- **").append(allSkills.size()).append("** 份 Skill\n- **").append(reports.size()).append("** 份视频分析\n- **").append(allCreators.size()).append("** 位博主\n\n## 按赛道浏览\n\n");
        drafts.values().stream().filter(d -> d.kind.equals("track")).forEach(d -> index.append("- ").append(link(root, d)).append('\n'));
        index.append("\n## 自由融合\n\n- ").append(link(root, fusion));
        List<Draft> manual = drafts.values().stream().filter(n -> n.kind.equals("note")).toList();
        if (!manual.isEmpty()) {
            index.append("\n\n## 自建文档\n\n");
            manual.forEach(n -> index.append("- ").append(link(root, n)).append(" — `").append(n.path).append("`\n"));
        }
        index.append("\n\n## 阅读与使用\n\n")
                .append("1. 从赛道索引进入博主，阅读视频分析或已提炼的 Skill。\n")
                .append("2. Skill 文末保留来源视频、上游 Skill 与归属链接；可以沿链接核对原始依据。\n")
                .append("3. 文件顶部的 YAML 属性记录文档身份、标签与来源编号。图谱的连线表示归属、来源或正文引用。\n")
                .append("4. 视频分析与方法 Skill 分开保存。缺少音频识别的材料保留限制，不将字幕当作完整口播。\n")
                .append("5. 下载整个知识库后，可以直接把文件夹作为 Obsidian 仓库打开，或让 AI 从 `index.md` 开始阅读。\n\n")
                .append("> 文档与目录由项目数据库保存。在知识库中可新建、改名、编辑和移动；分析与蒸馏结果继续自动归档。\n");
        root.body = index.toString();

        for (Draft note : drafts.values()) if (!List.of("skill", "analysis", "note").contains(note.kind) && !note.editableContent.isBlank())
            note.body = "# " + heading(note.title) + "\n\n" + note.editableContent.strip() + "\n\n" + note.body.replaceFirst("^# [^\\n]*\\n+", "");

        // User-authored Markdown links (including Obsidian [[wiki links]]) also become graph edges.
        List<KnowledgeDocument> metadata = drafts.values().stream().map(Draft::metadata).toList();
        for (Draft note : drafts.values()) for (String target : KnowledgePaths.targetKeys(note.editableContent, note.path, metadata))
            if (!target.equals(note.key)) edges.add(new KnowledgeEdge(note.key, target, "reference"));

        Map<String, KnowledgeDetail> notes = new LinkedHashMap<>();
        for (Draft draft : drafts.values()) {
            draft.extra.put("source_skill_ids", sources.stream().filter(s -> Objects.equals(s.getSkillId(), draft.skillId) && s.getSourceSkillId() != null).map(KnowledgeSource::getSourceSkillId).distinct().toList());
            draft.extra.put("source_video_ids", sources.stream().filter(s -> Objects.equals(s.getSkillId(), draft.skillId) && s.getVideoId() != null).map(KnowledgeSource::getVideoId).distinct().toList());
            String markdown = draft.markdown();
            notes.put(draft.key, new KnowledgeDetail(draft.metadata(), markdown, draft.body, draft.editableContent, digest(markdown)));
        }
        String revision = digest(String.join("\n", notes.values().stream().map(n -> n.document().path() + "\n" + n.markdown()).toList()) + JsonUtils.toJson(layout.folders()));
        try { writeFiles(notes, layout.folders()); } catch (IOException e) { throw new IllegalStateException("知识库文件同步失败：" + e.getMessage(), e); }
        KnowledgeSnapshot snapshot = new KnowledgeSnapshot(notes.values().stream().map(KnowledgeDetail::document).toList(), List.copyOf(edges), time(LocalDateTime.now()), revision, layout.folders());
        state = new State(Collections.unmodifiableMap(notes), snapshot);
        syncedGeneration = generation; lastCheck = System.currentTimeMillis();
        return snapshot;
    }

    private void writeFiles(Map<String, KnowledgeDetail> notes, List<KnowledgeFolder> folders) throws IOException {
        Path root = properties.dataPath().resolve("knowledge").normalize();
        if (!root.startsWith(properties.dataPath()) || Files.isSymbolicLink(root)) throw new IOException("知识库目录无效");
        Files.createDirectories(root);
        Path manifest = root.resolve(".knowledge-manifest.json");
        Set<String> previous = new LinkedHashSet<>();
        if (Files.exists(manifest)) previous.addAll(JsonUtils.toStringList(Files.readString(manifest)));
        Path directoryManifest = root.resolve(".knowledge-directories.json");
        List<String> previousDirectories = Files.exists(directoryManifest) ? JsonUtils.toStringList(Files.readString(directoryManifest)) : List.of();
        for (String stale : previous) safePath(root, stale);
        for (String stale : previousDirectories) safePath(root, stale);
        Set<String> folderPaths = new LinkedHashSet<>();
        for (KnowledgeFolder folder : folders) folderPaths.add(folder.path());
        Map<String, String> oldFolders = new HashMap<>(); previousDirectories.forEach(p -> oldFolders.put(KnowledgePaths.identity(p), p));
        for (String path : folderPaths.stream().sorted(Comparator.comparingInt(String::length).reversed()).toList()) {
            String old = oldFolders.get(KnowledgePaths.identity(path));
            if (old != null && !KnowledgePaths.basename(old).equals(KnowledgePaths.basename(path))) renameCase(root, old, KnowledgePaths.basename(path));
        }
        for (String folder : folderPaths) Files.createDirectories(safePath(root, folder));
        Set<String> ownedFiles = new HashSet<>(); previous.forEach(p -> ownedFiles.add(KnowledgePaths.identity(p)));
        Map<String, String> oldFiles = new HashMap<>(); previous.forEach(p -> oldFiles.put(KnowledgePaths.identity(p), p));
        Set<String> next = new LinkedHashSet<>();
        for (KnowledgeDetail note : notes.values()) {
            String relative = note.document().path();
            Path target = safePath(root, relative);
            if (Files.exists(target) && !ownedFiles.contains(KnowledgePaths.identity(relative))) throw new IOException("目标已有未收录的本地文件：" + relative);
            String old = oldFiles.get(KnowledgePaths.identity(relative));
            if (old != null && !KnowledgePaths.basename(old).equals(KnowledgePaths.basename(relative)))
                renameCase(root, KnowledgePaths.join(KnowledgePaths.parent(relative), KnowledgePaths.basename(old)), KnowledgePaths.basename(relative));
            Files.createDirectories(target.getParent());
            writeChanged(target, note.markdown()); next.add(relative);
        }
        // Never delete unknown user files, and never recursively delete a directory.
        Set<Path> emptyCandidates = new HashSet<>();
        Set<String> nextIds = new HashSet<>(), folderIds = new HashSet<>();
        next.forEach(p -> nextIds.add(KnowledgePaths.identity(p))); folderPaths.forEach(p -> folderIds.add(KnowledgePaths.identity(p)));
        for (String stale : previousDirectories) if (!folderIds.contains(KnowledgePaths.identity(stale))) emptyCandidates.add(safePath(root, stale));
        for (String stale : previous) {
            if (nextIds.contains(KnowledgePaths.identity(stale)) || !stale.endsWith(".md")) continue;
            Path target = safePath(root, stale);
            Files.deleteIfExists(target);
            for (Path parent = target.getParent(); parent != null && !parent.equals(root); parent = parent.getParent()) emptyCandidates.add(parent);
        }
        for (Path directory : emptyCandidates.stream().sorted(Comparator.reverseOrder()).toList()) {
            if (!folderIds.contains(KnowledgePaths.identity(root.relativize(directory).toString().replace('\\', '/'))) && Files.isDirectory(directory)) try (var children = Files.list(directory)) {
                if (children.findAny().isEmpty()) Files.delete(directory);
            }
        }
        writeChanged(manifest, JsonUtils.toJson(next));
        writeChanged(directoryManifest, JsonUtils.toJson(folderPaths));
    }

    private static void renameCase(Path root, String old, String newBasename) throws IOException {
        Path source = safePath(root, old);
        if (!Files.exists(source)) return;
        Path target = safePath(root, KnowledgePaths.join(KnowledgePaths.parent(old), newBasename));
        Path temporary = safePath(root, KnowledgePaths.join(KnowledgePaths.parent(old), ".knowledge-rename-" + UUID.randomUUID()));
        Files.move(source, temporary);
        try { Files.move(temporary, target); }
        catch (IOException e) { try { Files.move(temporary, source); } catch (IOException restore) { e.addSuppressed(restore); } throw e; }
    }

    static Path safePath(Path root, String relative) throws IOException {
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root) || target.equals(root)) throw new IOException("文档路径超出知识库");
        for (Path p = target; p != null && p.startsWith(root); p = p.getParent())
            if (Files.isSymbolicLink(p)) throw new IOException("知识库文档路径不能包含符号链接");
        return target;
    }

    private static void writeChanged(Path target, String content) throws IOException {
        if (Files.exists(target) && Files.readString(target).equals(content)) return;
        Path temporary = Files.createTempFile(target.getParent(), ".knowledge-", ".tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try { Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }

    private static final class Draft {
        final String key, kind;
        String path, title;
        List<String> aliases = List.of();
        String description = "", scope, updatedAt, body = "", editableContent = "";
        List<String> tags = List.of(); Long skillId, videoId, creatorId, trackId;
        final Map<String, Object> extra = new LinkedHashMap<>();
        Draft(String key, String path, String title, String kind) { this.key = key; this.path = path; this.title = text(title, "未命名"); this.kind = kind; }
        KnowledgeDocument metadata() { return new KnowledgeDocument(key, path, title, kind, description, tags, skillId, videoId, creatorId, trackId, scope, updatedAt, true, !key.equals("index"), aliases); }
        String markdown() {
            Map<String, Object> yaml = new LinkedHashMap<>();
            yaml.put("id", key); yaml.put("type", kind); yaml.put("title", title); yaml.put("description", description); yaml.put("tags", tags);
            if (!aliases.isEmpty()) yaml.put("aliases", aliases);
            if (scope != null) yaml.put("scope", scope);
            if (creatorId != null) yaml.put("creator_id", creatorId);
            if (trackId != null) yaml.put("track_id", trackId);
            if (videoId != null) yaml.put("video_id", videoId);
            if (updatedAt != null) yaml.put("updated", updatedAt);
            yaml.putAll(extra);
            StringBuilder result = new StringBuilder("---\n");
            yaml.forEach((key, value) -> result.append(key).append(": ").append(JsonUtils.toJson(value)).append('\n'));
            return result.append("---\n\n").append(body.strip()).append('\n').toString();
        }
    }

    private static void ensureUncategorized(Map<String, Draft> drafts, String folder) {
        if (folder.equals("未分类")) drafts.putIfAbsent("track-unclassified", new Draft("track-unclassified", "未分类/index.md", "未分类", "track"));
    }
    private static Long creatorTrack(List<CreatorVO> creators, Long id) { return creators.stream().filter(c -> Objects.equals(c.getId(), id)).map(CreatorVO::getTrackId).filter(Objects::nonNull).findFirst().orElse(null); }
    private static List<String> tags(String json) { return JsonUtils.toStringList(json == null ? "[]" : json).stream().filter(t -> !t.isBlank()).distinct().toList(); }
    private static String time(LocalDateTime value) { return value == null ? null : value.toString().replace('T', ' '); }
    private static String text(String value, String fallback) { return value == null || value.isBlank() ? fallback : value; }
    private static String heading(String value) { return value.replaceAll("[\\r\\n]+", " ").replace("[", "\\[").replace("]", "\\]"); }
    static String segment(String name, String suffix) {
        String clean = text(name, "未命名").replaceAll("[\\x00-\\x1f\\\\/:*?\"<>|]", "_").replaceAll("[. ]+$", "").strip();
        int[] points = clean.codePoints().limit(36).toArray();
        return text(new String(points, 0, points.length), "未命名") + "--" + suffix;
    }
    private static String relative(String from, String to) { return Path.of(from).getParent() == null ? to : Path.of(from).getParent().relativize(Path.of(to)).toString().replace('\\', '/'); }
    private static String link(Draft from, Draft to) {
        return "[" + heading(to.title) + "](" + KnowledgePaths.destination(from.path, to.path) + ")";
    }
    private static Draft resolve(String reference, String from, Collection<Draft> notes) {
        String name = reference.split("#", 2)[0].strip();
        try { name = URLDecoder.decode(name.replace("+", "%2B"), StandardCharsets.UTF_8); } catch (IllegalArgumentException ignored) { return null; }
        if (name.isBlank() || name.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) return null;
        String relative;
        try { relative = (Path.of(from).getParent() == null ? Path.of(name) : Path.of(from).getParent().resolve(name)).normalize().toString().replace('\\', '/'); }
        catch (InvalidPathException e) { return null; }
        for (Draft note : notes) if (note.path.equals(relative)) return note;
        for (Draft note : notes) if (note.path.equals(name) || note.key.equals(name)) return note;
        String finalName = name;
        List<Draft> matches = notes.stream().filter(n -> n.title.equals(finalName) || n.aliases.contains(finalName) || Path.of(n.path).getFileName().toString().equals(finalName)).toList();
        return matches.size() == 1 ? matches.getFirst() : null;
    }
    private static String relationLabel(String type) { return switch (type) { case "source_skill" -> "上游 Skill"; case "source_video" -> "来源视频分析"; default -> "归属索引"; }; }
    private static String kindLabel(String kind) { return switch (kind) { case "creator" -> "博主"; case "skill" -> "Skill 文档"; default -> "视频分析"; }; }
    private static String audioLabel(String status) { return switch (Objects.requireNonNullElse(status, "legacy")) { case "recognized" -> "已识别口播"; case "no_speech" -> "已识别，无可辨认语音"; case "no_audio" -> "原文件无音轨"; case "not_requested" -> "未开启"; case "unrecognized" -> "识别失败，保留限制"; case "legacy" -> "旧报告，尚未验证"; default -> "当前通道不可用，保留限制"; }; }
    private static String digest(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))).substring(0, 20); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
