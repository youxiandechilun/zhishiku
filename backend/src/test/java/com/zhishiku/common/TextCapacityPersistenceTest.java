package com.zhishiku.common;

import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import com.zhishiku.module.knowledge.entity.KnowledgeEntry;
import com.zhishiku.module.knowledge.service.KnowledgeEntryStore;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.entity.LlmProvider;
import com.zhishiku.module.llm.mapper.LlmModelMapper;
import com.zhishiku.module.llm.mapper.LlmProviderMapper;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.entity.VideoAnalysis;
import com.zhishiku.module.video.mapper.VideoMapper;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.support.MySqlFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

/** 同连接临时表中的真实 Mapper 回归，不调用模型、不修改业务记录。 */
@EnabledIfEnvironmentVariable(named = "ZHISHIKU_MYSQL_TEST_URL", matches = ".+")
class TextCapacityPersistenceTest {
    private static final String BODY = "长内容📹，保留换行和原文\n".repeat(6000);
    private static final String JSON = JsonUtils.toJson(List.of(BODY, "转义引号\"\\\n".repeat(3000)));
    private static final String MODEL = "供应商 / " + "model-".repeat(100);

    @Test
    void creatorProfilesAndVideoMediaListsPreserveFullExternalTextOnInsertAndUpdate() throws Exception {
        assertThat(JSON.getBytes(StandardCharsets.UTF_8).length).isGreaterThan(65_535);
        try (var db = new MySqlFixture("creator", "video")) {
            var creators = db.mapper(CreatorMapper.class);
            Creator creator = new Creator();
            creator.setSecUserId("text-capacity-creator"); creator.setHomepageUrl("https://www.douyin.com/user/test");
            creator.setNickname("博主📹".repeat(80)); creator.setRemark(BODY); creator.setFetchStatus("done");
            creators.insert(creator);
            creator.setSignature(BODY); creator.setUniqueId("自定义抖音号".repeat(100)); creator.setAvatar("");
            creator.setIpLocation("所在地".repeat(100)); creator.setFollowerCount(0L); creator.setTotalFavorited(0L); creator.setAwemeCount(1);
            creators.updateProfile(creator);
            Creator saved = creators.selectById(creator.getId());
            assertThat(saved.getNickname()).isEqualTo(creator.getNickname());
            assertThat(saved.getSignature()).isEqualTo(BODY); assertThat(saved.getRemark()).isEqualTo(BODY);
            assertThat(saved.getUniqueId()).isEqualTo(creator.getUniqueId()); assertThat(saved.getIpLocation()).isEqualTo(creator.getIpLocation());
            creators.updateEdit(creator.getId(), null, BODY + "更新");
            assertThat(creators.selectById(creator.getId()).getRemark()).endsWith("更新");

            var videos = db.mapper(VideoMapper.class);
            Video video = new Video(); video.setAwemeId("9999999999999999981"); video.setCreatorId(creator.getId());
            video.setTitle(BODY); video.setCover(""); video.setDuration(1d); video.setImagePost(true);
            video.setDiggCount(0L); video.setCommentCount(0L); video.setCollectCount(0L); video.setShareCount(0L);
            video.setMediaUrls(JSON); video.setMusicInfo(JSON); videos.upsert(video);
            assertThat(videos.selectByAwemeId(video.getAwemeId()).getMediaUrls()).isEqualTo(JSON);
            video.setMusicInfo(JSON + " "); videos.upsert(video);
            assertThat(videos.selectByAwemeId(video.getAwemeId()).getMusicInfo()).isEqualTo(JSON + " ");
            videos.updateMediaUrls(video.getId(), JSON + "\n");
            assertThat(videos.selectByAwemeId(video.getAwemeId()).getMediaUrls()).isEqualTo(JSON + "\n");
        }
    }

    @Test
    void analysisAndSkillsPreserveMetadataTagsModelLabelsAndSourceCreatorSnapshots() throws Exception {
        try (var db = new MySqlFixture("video_analysis", "skill", "skill_source")) {
            var analyses = db.mapper(VideoAnalysisMapper.class);
            VideoAnalysis report = new VideoAnalysis(); report.setVideoId(9999981L); report.setContent(BODY);
            report.setSummary(BODY); report.setTopic(BODY); report.setTags(JSON); report.setModelName(MODEL);
            report.setUsedAudio(false); report.setFrameCount(1); report.setInputTokens(1); report.setOutputTokens(1);
            report.setAudioStatus("not_requested"); report.setTranscript(BODY); analyses.upsert(report);
            VideoAnalysis stored = analyses.selectByVideoId(report.getVideoId());
            assertThat(stored.getSummary()).isEqualTo(BODY); assertThat(stored.getTopic()).isEqualTo(BODY);
            assertThat(stored.getTags()).isEqualTo(JSON); assertThat(stored.getModelName()).isEqualTo(MODEL);
            assertThat(stored.getContent()).isEqualTo(BODY); assertThat(stored.getTranscript()).isEqualTo(BODY);
            report.setSummary(BODY + "更新"); analyses.upsert(report);
            assertThat(analyses.selectByVideoId(report.getVideoId()).getSummary()).endsWith("更新");

            var skills = db.mapper(SkillMapper.class);
            Skill skill = new Skill(); skill.setName("有效技能名称"); skill.setScope("fusion"); skill.setDescription(BODY);
            skill.setTags(JSON); skill.setContent(BODY); skill.setModelName(MODEL); skill.setDirections(JSON); skill.setSourceSnapshot(JSON);
            skills.insert(skill);
            Skill saved = skills.selectById(skill.getId());
            assertThat(saved.getDescription()).isEqualTo(BODY); assertThat(saved.getTags()).isEqualTo(JSON);
            assertThat(saved.getDirections()).isEqualTo(JSON); assertThat(saved.getSourceSnapshot()).isEqualTo(JSON);
            assertThat(saved.getModelName()).isEqualTo(MODEL);
            skill.setDescription(BODY + "更新"); skills.update(skill);
            assertThat(skills.selectById(skill.getId()).getDescription()).endsWith("更新");
            SkillVO source = new SkillVO(); source.setId(9999982L); source.setName("来源技能"); source.setScope("creator");
            source.setCreatorNickname("长昵称📹".repeat(100)); source.setTrackName("赛道"); skills.insertSkillSource(skill.getId(), source);
            assertThat(db.jdbc.queryForObject("SELECT source_creator FROM skill_source WHERE skill_id=?", String.class, skill.getId()))
                    .isEqualTo(source.getCreatorNickname());
            skills.insertSkillSource(skill.getId(), source);
            assertThat(db.jdbc.queryForObject("SELECT COUNT(*) FROM skill_source", Long.class)).isEqualTo(1L);
        }
    }

    @Test
    void taskProgressPayloadResultAndFailureStorageDoNotFailWhileReportingLongMessages() throws Exception {
        try (var db = new MySqlFixture("task")) {
            var tasks = db.mapper(TaskMapper.class);
            Task task = new Task(); task.setType("analyze_video"); task.setTitle(BODY); task.setPayload(JSON); tasks.insert(task);
            tasks.markRunning(task.getId());
            String stage = "模型分析中（" + MODEL + "）";
            new TaskContext(task, tasks).progress(40, stage);
            tasks.updatePayload(task.getId(), JSON + " ");
            tasks.finish(task.getId(), "failed", BODY, JSON);
            Task stored = tasks.selectById(task.getId());
            assertThat(stored.getTitle()).isEqualTo(BODY); assertThat(stored.getStage()).isEqualTo(stage);
            assertThat(stored.getPayload()).isEqualTo(JSON + " "); assertThat(stored.getResult()).isEqualTo(JSON);
            assertThat(stored.getError()).isEqualTo(BODY); assertThat(stored.getLogs()).contains(stage);
            assertThat(stored.getStatus()).isEqualTo("failed");
        }
    }

    @Test
    void providerAccountAndKnowledgeMetadataRoundTripAndLongModelIdsRemainDistinct() throws Exception {
        try (var db = new MySqlFixture("llm_provider", "llm_model", "douyin_account", "knowledge_entry")) {
            var providers = db.mapper(LlmProviderMapper.class);
            LlmProvider provider = new LlmProvider(); provider.setName("测试供应商"); provider.setProtocol("chat");
            provider.setBaseUrl("https://provider.example/" + "path/".repeat(200)); provider.setApiKey("test-key-".repeat(200)); provider.setRemark(BODY);
            providers.insert(provider);
            LlmProvider savedProvider = providers.selectById(provider.getId());
            assertThat(savedProvider.getBaseUrl()).isEqualTo(provider.getBaseUrl());
            assertThat(savedProvider.getApiKey()).isEqualTo(provider.getApiKey()); assertThat(savedProvider.getRemark()).isEqualTo(BODY);

            var models = db.mapper(LlmModelMapper.class);
            for (String suffix : List.of("A", "B")) {
                LlmModel model = new LlmModel(); model.setProviderId(provider.getId()); model.setModelId("m".repeat(511) + suffix);
                model.setDisplayName(MODEL); model.setSupportsVision(true); model.setSupportsAudio(false); model.setContextLength(128000);
                model.setMaxOutputTokens(4096); model.setMaxImages(24); model.setTemperature(0.2); models.insert(model);
            }
            var savedModels = models.selectByProviderId(provider.getId(), null);
            assertThat(savedModels).hasSize(2); assertThat(savedModels.getFirst().getDisplayName()).isEqualTo(MODEL);
            assertThat(savedModels).extracting(LlmModel::getModelId).containsExactlyInAnyOrder("m".repeat(511) + "A", "m".repeat(511) + "B");
            assertThatThrownBy(() -> models.insert(savedModels.getFirst())).hasMessageContaining("Duplicate entry");

            var accounts = db.mapper(DouyinAccountMapper.class);
            DouyinAccount account = new DouyinAccount(); account.setName("长昵称📹".repeat(100)); account.setUid("9999981");
            account.setAvatar(""); account.setStateFile("test-only.json"); accounts.insert(account);
            accounts.updateStatus(account.getId(), "invalid", BODY);
            assertThat(accounts.selectById(account.getId()).getName()).isEqualTo(account.getName());
            assertThat(accounts.selectById(account.getId()).getLastError()).isEqualTo(BODY);

            var entries = new KnowledgeEntryStore(db.jdbc, new MockEnvironment().withProperty("spring.sql.init.mode", "never"));
            KnowledgeEntry entry = new KnowledgeEntry(); entry.setKey("note-text-capacity"); entry.setKind("note");
            entry.setPath("folder/".repeat(200) + "note.md"); entry.setTitle("笔记"); entry.setDescription(BODY); entry.setTags(JSON); entry.setContent(BODY);
            entries.save(entry);
            KnowledgeEntry saved = entries.all().getFirst();
            assertThat(saved.getPath()).isEqualTo(entry.getPath()); assertThat(saved.getDescription()).isEqualTo(BODY);
            assertThat(saved.getTags()).isEqualTo(JSON); assertThat(saved.getContent()).isEqualTo(BODY);
        }
    }
}
