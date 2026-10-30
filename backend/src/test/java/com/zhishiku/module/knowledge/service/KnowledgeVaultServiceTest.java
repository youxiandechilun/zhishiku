package com.zhishiku.module.knowledge.service;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.knowledge.vo.*;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.track.vo.TrackVO;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipInputStream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeVaultServiceTest {
    @TempDir Path data;
    final SkillMapper skills = mock(SkillMapper.class);
    final CreatorMapper creators = mock(CreatorMapper.class);
    final TrackMapper tracks = mock(TrackMapper.class);
    final VideoAnalysisMapper analyses = mock(VideoAnalysisMapper.class);
    final KnowledgeEntryStore entries = mock(KnowledgeEntryStore.class);
    KnowledgeVaultService vault;
    SkillVO first, second;

    @BeforeEach void fixture() {
        AppProperties props = new AppProperties(); props.setDataDir(data.toString());
        vault = new KnowledgeVaultService(props, skills, creators, tracks, analyses, entries);
        when(entries.all()).thenReturn(List.of());
        TrackVO track = new TrackVO(); track.setId(1L); track.setName("游戏"); track.setDescription("剧情方法");
        when(tracks.selectAll()).thenReturn(List.of(track));
        CreatorVO creator = new CreatorVO(); creator.setId(2L); creator.setTrackId(1L); creator.setNickname("博主 / 测试");
        when(creators.selectVaultCreators()).thenReturn(List.of(creator));
        KnowledgeAnalysis report = new KnowledgeAnalysis(); report.setVideoId(3L); report.setCreatorId(2L);
        report.setTitle("视频：开场 / 异常"); report.setContent("## 画面分析\n\n这是原始报告。"); report.setTags("[\"剧情\"]");
        report.setAwemeId("123456789"); report.setAudioStatus("unavailable");
        when(analyses.selectVaultReports()).thenReturn(List.of(report));
        first = skill(4L, "方法一", "# 方法一\n\n正文独有检索词。\n\n## 示例\n\n一个具体方法。");
        first.setCreatorId(2L); first.setTrackId(1L);
        second = skill(5L, "融合方法", "# 融合方法\n\n[[方法一]]\n\n```md\n[[融合方法]]\n```\n\n[[非法路径:?]]");
        second.setScope("fusion");
        when(skills.selectVaultSkills()).thenReturn(List.of(first, second));
        KnowledgeSource video = new KnowledgeSource(); video.setSkillId(4L); video.setVideoId(3L);
        KnowledgeSource parent = new KnowledgeSource(); parent.setSkillId(5L); parent.setSourceSkillId(4L); parent.setSourceName("方法一");
        KnowledgeSource deleted = new KnowledgeSource(); deleted.setSkillId(5L); deleted.setSourceSkillId(99L); deleted.setSourceName("已删上游");
        when(skills.selectVaultSources()).thenReturn(List.of(video, parent, deleted));
    }

    @Test void startupBackfillsRealMarkdownWithIndexesAndSourceLinksWithoutAnyModelCall() throws Exception {
        vault.run(new DefaultApplicationArguments());
        KnowledgeSnapshot snapshot = vault.snapshot();
        assertThat(snapshot.documents()).hasSize(7);
        assertThat(snapshot.edges()).contains(new KnowledgeEdge("skill-4", "analysis-3", "source_video"),
                new KnowledgeEdge("skill-5", "skill-4", "source_skill"), new KnowledgeEdge("skill-5", "skill-4", "reference"));
        assertThat(snapshot.edges()).noneMatch(e -> e.target().equals("skill-99"));
        KnowledgeDetail note = vault.document("skill-5");
        assertThat(note.markdown()).startsWith("---\nid: \"skill-5\"").contains("source_skill_ids: [4,99]", "已删上游", "上游已删除");
        assertThat(vault.document("analysis-3").content()).contains("当前通道不可用，保留限制");
        for (KnowledgeDocument document : snapshot.documents()) {
            Path file = data.resolve("knowledge").resolve(document.path()).normalize();
            assertThat(file).startsWith(data.resolve("knowledge"));
            assertThat(Files.readString(file)).isEqualTo(vault.document(document.key()).markdown());
        }
        String root = Files.readString(data.resolve("knowledge/index.md"));
        assertThat(root).contains("按赛道浏览", "自由融合/index.md");
    }

    @Test void renamedAndDeletedDocumentsAreReconciledWithoutRemovingUnknownUserFiles() throws Exception {
        vault.refresh();
        Path oldFile = data.resolve("knowledge").resolve(vault.document("skill-4").document().path());
        Path custom = oldFile.getParent().resolve("自己的笔记.md"); Files.writeString(custom, "不要删除");
        first.setName("改名后的方法"); first.setContent("# 改名后的方法\n\n更新。");
        vault.requestSync();
        KnowledgeDetail renamed = vault.document("skill-4");
        assertThat(renamed.document().path()).contains("改名后的方法");
        assertThat(oldFile).doesNotExist(); assertThat(custom).hasContent("不要删除");
        when(skills.selectVaultSkills()).thenReturn(List.of(second));
        vault.requestSync(); vault.snapshot();
        assertThat(data.resolve("knowledge").resolve(renamed.document().path())).doesNotExist();
        assertThat(custom).hasContent("不要删除");
        assertThat(vault.document("skill-5").content()).contains("上游已删除");
    }

    @Test void invalidationWaitsForCommitAndRollbackKeepsThePreviouslyPublishedSnapshot() {
        vault.refresh(); String previous = vault.snapshot().revision();
        first.setContent("# 方法一\n\n尚未提交的正文。");
        TransactionSynchronizationManager.initSynchronization();
        try { vault.requestSync(); assertThat(vault.snapshot().revision()).isEqualTo(previous); }
        finally { TransactionSynchronizationManager.clearSynchronization(); }
        assertThat(vault.snapshot().revision()).isEqualTo(previous);
        TransactionSynchronizationManager.initSynchronization();
        try { vault.requestSync(); TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit()); }
        finally { TransactionSynchronizationManager.clearSynchronization(); }
        assertThat(vault.snapshot().revision()).isNotEqualTo(previous);
        assertThat(vault.document("skill-4").content()).contains("尚未提交的正文");
    }

    @Test void archiveContainsUnicodeMarkdownPathsAndPreservesEveryFileAndIndex() throws Exception {
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(vault.exportZip()), StandardCharsets.UTF_8)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) if (!entry.isDirectory()) entries.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertThat(entries).hasSize(vault.snapshot().documents().size()).containsKey("index.md");
        for (KnowledgeDocument note : vault.snapshot().documents()) assertThat(entries.get(note.path())).isEqualTo(vault.document(note.key()).markdown());
        assertThat(entries.keySet()).allMatch(name -> name.endsWith(".md") && !name.contains(".."));
    }

    @Test void searchFindsBodyTextAndDoesNotRequireTheTermInTitleOrTags() {
        assertThat(vault.search("正文独有检索词")).extracting(r -> r.document().key()).contains("skill-4");
        assertThat(vault.search("正文独有检索词").getFirst().excerpt()).contains("正文独有检索词");
        assertThat(vault.search("不存在的检索词")).isEmpty();
    }

    @Test void filenamesAreSafeAndAStaleManifestCannotDeleteOutsideTheVault() throws Exception {
        assertThat(KnowledgeVaultService.segment("../CON: 测试/文件", "s7")).doesNotContain("/", "\\", ":").endsWith("--s7");
        assertThatThrownBy(() -> KnowledgeVaultService.safePath(data, "../outside.md")).isInstanceOf(java.io.IOException.class);
        vault.refresh(); Path outside = data.resolve("outside.md"); Files.writeString(outside, "保留");
        Files.writeString(data.resolve("knowledge/.knowledge-manifest.json"), JsonUtils.toJson(List.of("../outside.md")));
        assertThatThrownBy(vault::refresh).isInstanceOf(IllegalStateException.class);
        assertThat(outside).hasContent("保留");
    }

    @Test void longAnalysisCaptionsBecomeShortTitlesAndKeepTheirOriginalAliasesAndStablePaths() {
        KnowledgeAnalysis report = new KnowledgeAnalysis(); report.setVideoId(3L); report.setCreatorId(2L);
        String original = "比别人早一天，就是比别人值钱一天 " + "赚钱的完整说明".repeat(30);
        report.setTitle(original); report.setContent("## 画面分析\n\n报告正文");
        when(analyses.selectVaultReports()).thenReturn(List.of(report));
        second.setContent("[[" + original + "]]");
        KnowledgeDetail note = vault.document("analysis-3");
        assertThat(note.document().title()).isEqualTo("比别人早一天，就是比别人值钱一天");
        assertThat(note.document().aliases()).containsExactly(original);
        assertThat(note.document().path()).endsWith(KnowledgeVaultService.segment(original, "v3") + ".md");
        assertThat(note.content()).startsWith("# 比别人早一天，就是比别人值钱一天\n");
        assertThat(note.markdown()).contains("aliases:", original);
        assertThat(KnowledgePaths.resolve(original, "index.md", vault.snapshot().documents())).isEqualTo(note.document());
        assertThat(vault.snapshot().edges()).contains(new KnowledgeEdge("skill-5", "analysis-3", "reference"));
        assertThat(report.getTitle()).isEqualTo(original);
    }

    private static SkillVO skill(long id, String name, String content) {
        SkillVO s = new SkillVO(); s.setId(id); s.setName(name); s.setContent(content); s.setScope("focused");
        s.setDescription("具体的可复用方法"); s.setTags("[\"游戏\",\"剧情\"]"); s.setUpdateTime(LocalDateTime.of(2026, 10, 21, 12, 0)); return s;
    }
}
