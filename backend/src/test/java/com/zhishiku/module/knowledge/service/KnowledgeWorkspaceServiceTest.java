package com.zhishiku.module.knowledge.service;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.knowledge.dto.*;
import com.zhishiku.module.knowledge.entity.KnowledgeEntry;
import com.zhishiku.module.knowledge.vo.*;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.*;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipInputStream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeWorkspaceServiceTest {
    @TempDir Path data;
    KnowledgeVaultService vault;
    KnowledgeWorkspaceService workspace;
    KnowledgeEntryStore store = mock(KnowledgeEntryStore.class);
    SkillMapper skills = mock(SkillMapper.class);
    CreatorMapper creators = mock(CreatorMapper.class);
    Map<String, KnowledgeEntry> saved = new LinkedHashMap<>();
    List<SkillVO> sourceSkills = new ArrayList<>();
    CreatorVO creator;

    @BeforeEach void setup() {
        when(store.all()).thenAnswer(inv -> new ArrayList<>(saved.values()));
        doAnswer(inv -> { KnowledgeEntry e = inv.getArgument(0); e.setUpdateTime(LocalDateTime.now()); saved.put(e.getKey(), e); return null; }).when(store).save(any());
        when(skills.selectVaultSkills()).thenReturn(sourceSkills);
        when(skills.selectVaultSources()).thenReturn(List.of());
        when(skills.selectById(anyLong())).thenAnswer(inv -> {
            SkillVO v = sourceSkills.stream().filter(s -> s.getId().equals(inv.getArgument(0))).findFirst().orElse(null);
            if (v == null) return null;
            Skill s = new Skill(); s.setId(v.getId()); s.setName(v.getName()); s.setDescription(v.getDescription()); s.setContent(v.getContent()); s.setTags(v.getTags()); return s;
        });
        when(skills.update(any())).thenAnswer(inv -> {
            Skill s = inv.getArgument(0); SkillVO v = sourceSkills.stream().filter(n -> n.getId().equals(s.getId())).findFirst().orElseThrow();
            v.setName(s.getName()); v.setContent(s.getContent()); v.setDescription(s.getDescription()); v.setTags(s.getTags()); return 1;
        });
        creator = new CreatorVO(); creator.setId(2L); creator.setNickname("博主");
        when(creators.selectVaultCreators()).thenReturn(List.of(creator));
        SkillVO s = new SkillVO(); s.setId(3L); s.setName("方法"); s.setCreatorId(2L); s.setScope("focused"); s.setContent("# 方法\n\n原始方法。"); s.setTags("[]"); sourceSkills.add(s);
        AppProperties props = new AppProperties(); props.setDataDir(data.toString());
        vault = new KnowledgeVaultService(props, skills, creators, mock(TrackMapper.class), mock(VideoAnalysisMapper.class), store);
        TransactionTemplate transactions = mock(TransactionTemplate.class);
        when(transactions.execute(any())).thenAnswer(inv -> ((TransactionCallback<?>) inv.getArgument(0)).doInTransaction(new SimpleTransactionStatus()));
        workspace = new KnowledgeWorkspaceService(vault, store, skills, transactions);
    }

    String revision() { return vault.snapshot().revision(); }
    KnowledgeMutation folder(String name, String parent) { return workspace.create(new KnowledgeCreateDTO(name, parent, revision()), true); }
    KnowledgeMutation note(String name, String parent) { return workspace.create(new KnowledgeCreateDTO(name, parent, revision()), false); }
    KnowledgeEditDTO edit(String key, String title, String content) { return new KnowledgeEditDTO(title, "简介", List.of("测试"), content, vault.document(key).version()); }

    @Test void emptyFoldersAndMarkdownSurviveResyncAndExport() throws Exception {
        String folder = folder("自己的笔记", "").key();
        assertThat(vault.snapshot().folders()).anyMatch(f -> f.key().equals(folder));
        assertThat(data.resolve("knowledge/自己的笔记")).isDirectory();
        String note = note("新文档.md", folder).key();
        workspace.update(note, edit(note, "新文档", "# 新文档\n\n独有内容 [[方法]]。"));
        vault.requestSync(); vault.refresh();
        assertThat(vault.document(note).document().path()).isEqualTo("自己的笔记/新文档.md");
        assertThat(vault.search("独有内容")).extracting(r -> r.document().key()).contains(note);
        assertThat(vault.snapshot().edges()).contains(new KnowledgeEdge(note, "skill-3", "reference"));
        assertThat(vault.document("index").content()).contains("自建文档", "自己的笔记/新文档.md");
        folder("仍然为空", ""); vault.refresh();
        Set<String> archive = new HashSet<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(vault.exportZip()), StandardCharsets.UTF_8)) { for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) archive.add(e.getName()); }
        assertThat(archive).contains("自己的笔记/", "自己的笔记/新文档.md", "仍然为空/");
    }

    @Test void movingAndRenamingKeepWikiAndRelativeLinksAndStableIds() throws Exception {
        String a = folder("A", "").key(), b = folder("B", "").key();
        String first = note("第一篇", a).key(), second = note("第二篇", a).key();
        workspace.update(second, edit(second, "第二篇", "[来源](第一篇.md#片段) 和 [[第一篇|别名]]。\n\n`[[第一篇]]`\n```md\n[示例](第一篇.md)\n```"));
        workspace.update(first, edit(first, "第一篇", "[另一篇](第二篇.md)"));
        workspace.move(first, new KnowledgeMoveDTO(b, revision()));
        workspace.rename(first, new KnowledgeRenameDTO("重新命名", revision()));
        assertThat(vault.document(first).document().path()).isEqualTo("B/重新命名.md");
        assertThat(vault.document(second).editableContent()).contains("../B/重新命名.md#片段", "[[B/重新命名|别名]]", "`[[第一篇]]`", "[示例](第一篇.md)");
        assertThat(vault.document(first).editableContent()).contains("../A/第二篇.md");
        assertThat(vault.snapshot().edges()).contains(new KnowledgeEdge(second, first, "reference"), new KnowledgeEdge(first, second, "reference"));
        assertThat(data.resolve("knowledge/A/第一篇.md")).doesNotExist();
        assertThat(data.resolve("knowledge/B/重新命名.md")).exists();
    }

    @Test void movingAnAutoFolderKeepsFutureArchiveInItsNewLocation() {
        String destination = folder("整理后", "").key();
        KnowledgeFolder source = vault.snapshot().folders().stream().filter(f -> f.path().endsWith("博主--c2")).findFirst().orElseThrow();
        workspace.rename(source.key(), new KnowledgeRenameDTO("收藏博主", revision()));
        workspace.move(source.key(), new KnowledgeMoveDTO(destination, revision()));
        assertThat(vault.document("skill-3").document().path()).startsWith("整理后/收藏博主/Skills/");
        creator.setNickname("外部修改昵称");
        SkillVO another = new SkillVO(); another.setId(4L); another.setName("新增 Skill"); another.setCreatorId(2L); another.setContent("新方法"); another.setScope("focused"); sourceSkills.add(another);
        vault.requestSync(); vault.refresh();
        assertThat(vault.document("skill-4").document().path()).startsWith("整理后/收藏博主/Skills/");
        assertThat(vault.snapshot().folders()).anyMatch(f -> f.key().equals(source.key()) && f.path().equals("整理后/收藏博主"));
    }

    @Test void collisionsCyclesTraversalStaleEditorsAndUnknownLocalFilesAreRejected() throws Exception {
        String a = folder("A", "").key(); String child = folder("子目录", a).key();
        String key = note("正文", a).key();
        String original = vault.document(key).version();
        assertThatThrownBy(() -> note("正文.MD", a)).isInstanceOf(BizException.class).hasMessageContaining("同名");
        assertThatThrownBy(() -> folder("../外部", "")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> workspace.move(a, new KnowledgeMoveDTO(child, revision()))).isInstanceOf(BizException.class).hasMessageContaining("子文件夹");
        workspace.update(key, edit(key, "正文", "第一次保存"));
        assertThatThrownBy(() -> workspace.update(key, new KnowledgeEditDTO("正文", "", List.of(), "覆盖", original))).isInstanceOf(BizException.class).hasMessageContaining("已被其他操作更新");
        Files.writeString(data.resolve("knowledge/本地文件.md"), "保留我");
        assertThatThrownBy(() -> note("本地文件", "")).isInstanceOf(BizException.class).hasMessageContaining("本地文件");
        assertThat(data.resolve("knowledge/本地文件.md")).hasContent("保留我");
        String stale = revision(); folder("另一个目录", "");
        assertThatThrownBy(() -> workspace.rename(a, new KnowledgeRenameDTO("改名", stale))).isInstanceOf(BizException.class).hasMessageContaining("目录已更新");
        assertThat(vault.document(key).editableContent()).isEqualTo("第一次保存");
    }

    @Test void caseOnlyFolderAndNoteRenamesDoNotDeleteTheirContents() throws Exception {
        String folder = folder("Folder", "").key(); String key = note("Note", folder).key();
        workspace.update(key, edit(key, "Note", "大小写改名后仍保留"));
        workspace.rename(folder, new KnowledgeRenameDTO("folder", revision()));
        workspace.rename(key, new KnowledgeRenameDTO("note", revision()));
        assertThat(vault.document(key).document().path()).isEqualTo("folder/note.md");
        assertThat(data.resolve("knowledge/folder/note.md")).hasContent(vault.document(key).markdown());
        assertThat(Files.list(data.resolve("knowledge/folder")).map(p -> p.getFileName().toString()).toList()).containsExactly("note.md");
    }

    @Test void indexEditingKeepsAutomaticContentsAndSkillEditsUpdateTheSource() {
        workspace.update("index", edit("index", "知识库索引", "手写的说明 [[方法]]"));
        String custom = note("新笔记", "").key();
        assertThat(vault.document("index").content()).contains("手写的说明", "新笔记.md");
        assertThat(vault.document("index").editableContent()).isEqualTo("手写的说明 [[方法]]");
        workspace.update("skill-3", edit("skill-3", "新的方法名称", "# 新的方法名称\n\n改过的方法"));
        assertThat(sourceSkills.getFirst().getContent()).contains("改过的方法");
        assertThat(sourceSkills.getFirst().getName()).isEqualTo("新的方法名称");
        assertThat(vault.document("skill-3").document().key()).isEqualTo("skill-3");
        assertThat(vault.document(custom).document().kind()).isEqualTo("note");
    }

    @Test void unicodePercentPlusAndBracketsAreEncodedAndCodeExamplesDoNotBecomeGraphEdges() {
        String target = note("A+B 20% [记录]", "").key();
        String reference = note("引用", "").key();
        workspace.update(reference, edit(reference, "引用", "[来源](A+B%2020%25%20%5B记录%5D.md#说明)\n\n`[[方法]]`\n~~~md\n[[方法]]\n~~~\n"));
        String destination = folder("新目录", "").key();
        workspace.move(target, new KnowledgeMoveDTO(destination, revision()));
        assertThat(vault.document(reference).editableContent()).contains("新目录/A+B%2020%25%20%5B记录%5D.md#说明", "`[[方法]]`", "~~~md\n[[方法]]\n~~~");
        assertThat(vault.document("index").content()).contains("新目录/A+B%2020%25%20%5B记录%5D.md");
        assertThat(vault.snapshot().edges()).contains(new KnowledgeEdge(reference, target, "reference"));
        assertThat(vault.snapshot().edges()).doesNotContain(new KnowledgeEdge(reference, "skill-3", "reference"));
    }

    @Test void trashRetainsFullContentAndFolderRestoreRecoversItsNotesAndEmptyChildren() throws Exception {
        String parent = folder("可恢复", "").key();
        String child = folder("空子目录", parent).key();
        String note = note("正文", parent).key();
        workspace.update(note, edit(note, "正文", "应该可以完整恢复 [[方法]]。"));
        workspace.trash(parent, new KnowledgeRevisionDTO(revision()));
        assertThat(vault.snapshot().documents()).noneMatch(d -> d.key().equals(note));
        assertThat(vault.snapshot().folders()).noneMatch(f -> f.key().equals(parent) || f.key().equals(child));
        assertThat(workspace.trashItems()).extracting(KnowledgeTrashItem::key).contains(parent, child, note);
        assertThat(saved.get(note).getContent()).contains("完整恢复");
        assertThat(data.resolve("knowledge/可恢复/正文.md")).doesNotExist();
        workspace.restore(parent, new KnowledgeRevisionDTO(revision()));
        assertThat(vault.document(note).editableContent()).contains("完整恢复");
        assertThat(data.resolve("knowledge/可恢复/空子目录")).isDirectory();
        assertThat(workspace.trashItems()).isEmpty();
    }

    @Test void restoringIntoAnOccupiedPathKeepsBothTheSavedTrashAndTheLiveDocument() {
        String old = note("同名", "").key(); workspace.update(old, edit(old, "同名", "回收站里的原文"));
        workspace.trash(old, new KnowledgeRevisionDTO(revision()));
        String live = note("同名", "").key(); workspace.update(live, edit(live, "同名", "现有文档"));
        assertThatThrownBy(() -> workspace.restore(old, new KnowledgeRevisionDTO(revision()))).isInstanceOf(BizException.class).hasMessageContaining("同名");
        assertThat(vault.document(live).editableContent()).isEqualTo("现有文档");
        assertThat(saved.get(old).getContent()).isEqualTo("回收站里的原文");
        assertThat(workspace.trashItems()).extracting(KnowledgeTrashItem::key).contains(old);
    }
}
