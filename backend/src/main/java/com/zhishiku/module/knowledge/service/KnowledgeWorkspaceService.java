package com.zhishiku.module.knowledge.service;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.knowledge.dto.*;
import com.zhishiku.module.knowledge.entity.KnowledgeEntry;
import com.zhishiku.module.knowledge.vo.*;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import static com.zhishiku.module.knowledge.service.KnowledgePaths.*;

@Service
@RequiredArgsConstructor
public class KnowledgeWorkspaceService {
    private final KnowledgeVaultService vault;
    private final KnowledgeEntryStore store;
    private final SkillMapper skills;
    private final TransactionTemplate transactions;

    public List<KnowledgeTrashItem> trashItems() {
        return store.all().stream().filter(e -> e.getKind().startsWith("trash-"))
                .map(e -> new KnowledgeTrashItem(e.getKey(), e.getPath(), e.getTitle(), e.getKind().substring(6), e.getUpdateTime()))
                .sorted(Comparator.comparing(KnowledgeTrashItem::trashedAt).reversed()).toList();
    }

    /** Retain the full row and expose restoration through the normal product UI. */
    public KnowledgeMutation trash(String key, KnowledgeRevisionDTO request) {
        return mutate(request.revision(), before -> {
            KnowledgeFolder sourceFolder = folder(key, before);
            KnowledgeDocument sourceDoc = document(key, before);
            BizException.isTrue(sourceFolder != null || sourceDoc != null, "文件或文件夹不存在");
            Set<String> keys = new HashSet<>(); keys.add(key);
            if (sourceFolder != null) {
                before.folders().stream().filter(f -> within(f.path(), sourceFolder.path())).forEach(f -> keys.add(f.key()));
                before.documents().stream().filter(d -> within(d.path(), sourceFolder.path())).forEach(d -> keys.add(d.key()));
            }
            BizException.isTrue(before.documents().stream().filter(d -> keys.contains(d.key())).allMatch(d -> d.kind().equals("note"))
                    && before.folders().stream().filter(f -> keys.contains(f.key())).allMatch(f -> f.key().startsWith("folder-")),
                    "此目录含自动归档内容，请先移出这些文档；回收站用于自建笔记和文件夹");
            Map<String, KnowledgeEntry> saved = saved();
            for (String selected : keys) {
                KnowledgeEntry e = BizException.notNull(saved.get(selected), "此项不是自建文档或文件夹");
                BizException.isTrue(List.of("note", "folder").contains(e.getKind()), "此项不能移入回收站");
                e.setKind("trash-" + e.getKind()); store.save(e);
            }
            return key;
        });
    }

    public KnowledgeMutation restore(String key, KnowledgeRevisionDTO request) {
        return mutate(request.revision(), before -> {
            Map<String, KnowledgeEntry> saved = saved();
            KnowledgeEntry source = BizException.notNull(saved.get(key), "回收站中不存在此项");
            BizException.isTrue(source.getKind().startsWith("trash-"), "此项已恢复");
            List<KnowledgeEntry> restoring = saved.values().stream().filter(e -> e.getKind().startsWith("trash-")
                    && (e.getKey().equals(key) || source.getKind().equals("trash-folder") && within(e.getPath(), source.getPath()))).toList();
            // Validate every path before changing any row; a conflict never overwrites live content.
            for (KnowledgeEntry e : restoring) {
                if (e.getKind().equals("trash-note")) vacant(e.getPath(), Set.of(), before);
                else {
                    BizException.isTrue(before.documents().stream().noneMatch(d -> identity(d.path()).equals(identity(e.getPath()))), "原位置已被文档占用，请先处理同名冲突后恢复");
                    try { Path path = KnowledgeVaultService.safePath(vault.vaultRoot(), e.getPath()); BizException.isTrue(!Files.exists(path) || Files.isDirectory(path), "原位置已被本地文件占用"); }
                    catch (IOException exception) { throw new BizException("恢复路径不可用：" + exception.getMessage()); }
                }
            }
            for (KnowledgeEntry e : restoring) { e.setKind(e.getKind().substring(6)); store.save(e); }
            return key;
        });
    }

    public KnowledgeMutation create(KnowledgeCreateDTO request, boolean folder) {
        return mutate(request.revision(), before -> {
            String path = join(folderPath(request.parentKey(), before), name(request.name(), !folder));
            vacant(path, Set.of(), before);
            KnowledgeEntry entry = new KnowledgeEntry();
            entry.setKey((folder ? "folder-" : "note-") + UUID.randomUUID()); entry.setKind(folder ? "folder" : "note");
            entry.setPath(path); entry.setTitle(folder ? basename(path) : basename(path).replaceFirst("(?i)\\.md$", ""));
            if (!folder) { entry.setContent(""); entry.setDescription(""); entry.setTags("[]"); }
            store.save(entry); return entry.getKey();
        });
    }

    public KnowledgeMutation rename(String key, KnowledgeRenameDTO request) {
        return mutate(request.revision(), before -> {
            KnowledgeFolder folder = folder(key, before);
            KnowledgeDocument doc = document(key, before);
            BizException.isTrue(folder != null || doc != null, "文件或文件夹不存在，请刷新后重试");
            BizException.isTrue(doc == null || doc.movable(), "总索引是知识库的固定入口，可以编辑补充说明，不能改名或移动");
            String filename = name(request.name(), folder == null);
            if (doc != null && filename.equals(doc.title() + ".md")) return key;
            String path = folder != null ? folder.path() : doc.path();
            relocate(key, join(parent(path), filename), folder == null ? filename.substring(0, filename.length() - 3) : filename, before);
            return key;
        });
    }

    public KnowledgeMutation move(String key, KnowledgeMoveDTO request) {
        return mutate(request.revision(), before -> {
            KnowledgeFolder folder = folder(key, before);
            KnowledgeDocument doc = document(key, before);
            BizException.isTrue(folder != null || doc != null, "文件或文件夹不存在，请刷新后重试");
            BizException.isTrue(doc == null || doc.movable(), "总索引是知识库的固定入口，不能移动");
            String destination = folderPath(request.parentKey(), before);
            if (folder != null) BizException.isTrue(!within(identity(destination), identity(folder.path())), "不能把文件夹移到自身或其子文件夹内");
            String old = folder != null ? folder.path() : doc.path();
            relocate(key, join(destination, basename(old)), null, before);
            return key;
        });
    }

    public KnowledgeMutation update(String key, KnowledgeEditDTO request) {
        return mutate(null, before -> {
            KnowledgeDocument doc = BizException.notNull(document(key, before), "文档不存在或已删除");
            KnowledgeDetail detail = vault.document(key);
            BizException.isTrue(detail.version().equals(request.version()), "文档已被其他操作更新，请先重新读取文档后再保存；当前修改仍保留在编辑器中");
            if (doc.kind().equals("skill")) BizException.isTrue(!request.content().isBlank(), "Skill 正文不能为空");
            String filename = name(request.name(), true), title = filename.substring(0, filename.length() - 3);
            BizException.isTrue(doc.movable() || title.equals(doc.title()), "总索引名称固定，请只编辑补充说明");
            String targetPath = title.equals(doc.title()) ? doc.path() : join(parent(doc.path()), filename);
            Map<String, String> after = before.documents().stream().collect(java.util.stream.Collectors.toMap(KnowledgeDocument::key, KnowledgeDocument::path));
            if (!targetPath.equals(doc.path())) { relocate(key, targetPath, title, before); after.put(key, targetPath); }
            Map<String, KnowledgeEntry> saved = saved();
            String content = rewrite(request.content(), doc.path(), targetPath, before.documents(), after);
            content = renamedHeading(content, doc.title(), title);
            if (doc.kind().equals("skill")) {
                Skill skill = BizException.notNull(skills.selectById(doc.skillId()), "Skill 已删除");
                skill.setName(title); skill.setDescription(Objects.requireNonNullElse(request.description(), ""));
                skill.setTags(JsonUtils.toJson(request.tags() == null ? List.of() : request.tags().stream().distinct().toList()));
                skill.setContent(content); skills.update(skill);
            } else {
                KnowledgeEntry entry = entry(doc, saved);
                entry.setTitle(title); entry.setDescription(Objects.requireNonNullElse(request.description(), ""));
                entry.setTags(JsonUtils.toJson(request.tags() == null ? List.of() : request.tags().stream().distinct().toList()));
                entry.setContent(content); store.save(entry);
            }
            return key;
        });
    }

    private KnowledgeMutation mutate(String expectedRevision, Function<KnowledgeSnapshot, String> change) {
        synchronized (vault) {
            String key = transactions.execute(status -> {
                store.lock();
                KnowledgeSnapshot before = vault.refresh();
                if (expectedRevision != null) BizException.isTrue(expectedRevision.equals(before.revision()), "知识库目录已更新，请刷新后重试");
                return change.apply(before);
            });
            vault.requestSync();
            return new KnowledgeMutation(vault.refresh(), key);
        }
    }

    private void relocate(String key, String target, String title, KnowledgeSnapshot before) {
        KnowledgeFolder movingFolder = folder(key, before);
        KnowledgeDocument movingDoc = document(key, before);
        String old = movingFolder != null ? movingFolder.path() : movingDoc.path();
        if (old.equals(target)) return;
        Set<String> affected = new HashSet<>(); affected.add(key);
        if (movingFolder != null) {
            before.folders().stream().filter(f -> within(f.path(), old)).forEach(f -> affected.add(f.key()));
            before.documents().stream().filter(d -> within(d.path(), old)).forEach(d -> affected.add(d.key()));
        }
        vacant(target, affected, before);
        Map<String, KnowledgeEntry> saved = saved();
        Map<String, String> after = new LinkedHashMap<>();
        for (KnowledgeDocument doc : before.documents()) {
            String path = affected.contains(doc.key()) ? target + doc.path().substring(old.length()) : doc.path();
            after.put(doc.key(), path);
            if (affected.contains(doc.key())) {
                KnowledgeEntry e = entry(doc, saved); e.setPath(path);
                if (key.equals(doc.key()) && title != null) e.setTitle(title);
                store.save(e);
            }
        }
        if (movingFolder != null) {
            // Also move persisted aliases that share an auto-generated folder's physical path.
            for (KnowledgeEntry e : new ArrayList<>(saved.values())) if (e.getKind().equals("folder") && within(e.getPath(), old)) {
                e.setPath(target + e.getPath().substring(old.length())); if (e.getKey().equals(key) && title != null) e.setTitle(title); store.save(e);
            }
            for (KnowledgeFolder f : before.folders()) if (affected.contains(f.key())) {
                KnowledgeEntry e = saved.computeIfAbsent(f.key(), ignored -> { KnowledgeEntry n = new KnowledgeEntry(); n.setKey(f.key()); n.setKind("folder"); return n; });
                e.setPath(target + f.path().substring(old.length())); e.setTitle(f.key().equals(key) && title != null ? title : f.name()); store.save(e);
            }
        }
        for (KnowledgeDocument doc : before.documents()) {
            KnowledgeDetail detail = vault.document(doc.key());
            String content = rewrite(detail.editableContent(), doc.path(), after.get(doc.key()), before.documents(), after);
            if (doc.key().equals(key) && title != null) content = renamedHeading(content, doc.title(), title);
            if (doc.kind().equals("skill")) {
                if (!content.equals(detail.editableContent()) || doc.key().equals(key) && title != null) {
                    Skill skill = BizException.notNull(skills.selectById(doc.skillId()), "来源 Skill 已更新，请重试");
                    skill.setContent(content); if (doc.key().equals(key) && title != null) skill.setName(title); skills.update(skill);
                }
            } else if (!content.equals(detail.editableContent())) { KnowledgeEntry e = entry(doc, saved); e.setContent(content); store.save(e); }
        }
    }

    private void vacant(String path, Set<String> affected, KnowledgeSnapshot before) {
        BizException.isTrue(path.length() <= 1024, "目录层级或名称过长，请缩短路径");
        String id = identity(path);
        BizException.isTrue(before.documents().stream().noneMatch(d -> !affected.contains(d.key()) && identity(d.path()).equals(id))
                && before.folders().stream().noneMatch(f -> !affected.contains(f.key()) && identity(f.path()).equals(id)), "目标目录已存在同名文件或文件夹");
        try {
            Path target = KnowledgeVaultService.safePath(vault.vaultRoot(), path);
            if (Files.exists(target)) {
                List<String> owned = new ArrayList<>();
                before.documents().stream().filter(d -> affected.contains(d.key())).forEach(d -> owned.add(d.path()));
                before.folders().stream().filter(f -> affected.contains(f.key())).forEach(f -> owned.add(f.path()));
                boolean same = false;
                for (String old : owned) if (identity(old).equals(id) && Files.isSameFile(target, KnowledgeVaultService.safePath(vault.vaultRoot(), old))) same = true;
                BizException.isTrue(same, "目标路径已有本地文件或文件夹，请换一个名称");
            }
        } catch (IOException e) { throw new BizException("文件路径不可用：" + e.getMessage()); }
    }

    private Map<String, KnowledgeEntry> saved() { Map<String, KnowledgeEntry> map = new HashMap<>(); store.all().forEach(e -> map.put(e.getKey(), e)); return map; }
    private static KnowledgeEntry entry(KnowledgeDocument doc, Map<String, KnowledgeEntry> saved) {
        return saved.computeIfAbsent(doc.key(), key -> { KnowledgeEntry e = new KnowledgeEntry(); e.setKey(key); e.setKind(doc.kind().equals("note") ? "note" : "override"); return e; });
    }
    private static KnowledgeFolder folder(String key, KnowledgeSnapshot snapshot) { return snapshot.folders().stream().filter(f -> f.key().equals(key)).findFirst().orElse(null); }
    private static KnowledgeDocument document(String key, KnowledgeSnapshot snapshot) { return snapshot.documents().stream().filter(d -> d.key().equals(key)).findFirst().orElse(null); }
    private static String folderPath(String key, KnowledgeSnapshot snapshot) { return key == null || key.isBlank() ? "" : BizException.notNull(folder(key, snapshot), "目标文件夹不存在，请刷新后重试").path(); }
    private static String renamedHeading(String content, String old, String title) {
        String prefix = "# " + old;
        return !old.equals(title) && (content.equals(prefix) || content.startsWith(prefix + "\n") || content.startsWith(prefix + "\r\n")) ? "# " + title + content.substring(prefix.length()) : content;
    }
}
