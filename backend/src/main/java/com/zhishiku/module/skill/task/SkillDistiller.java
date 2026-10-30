package com.zhishiku.module.skill.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.entity.VideoAnalysis;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 把若干条视频的分析报告提炼成一项技能并入库
 */
@Component
@RequiredArgsConstructor
public class SkillDistiller {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final VideoMapper videoMapper;
    private final VideoAnalysisMapper analysisMapper;
    private final SkillMapper skillMapper;
    private final LlmClient llmClient;
    private final PromptTemplates prompts;
    private final TransactionTemplate tx;

    public Skill distill(TaskContext ctx, ActiveModelVO model, CreatorVO creator, List<Long> videoIds, String focus) {
        List<Video> videos = videoMapper.selectByIds(videoIds);
        Map<Long, VideoAnalysis> analyses = analysisMapper.selectByVideoIds(videoIds).stream()
                .collect(Collectors.toMap(VideoAnalysis::getVideoId, Function.identity()));
        List<Video> usable = videos.stream().filter(v -> analyses.containsKey(v.getId())).toList();
        if (usable.isEmpty()) {
            throw new IllegalStateException("所选视频都没有分析报告");
        }

        // 按模型上下文预留输出空间后，平均分给每份报告（中文约 1 字 ≈ 1 token，保守估算）
        int budget = Math.max(8000, model.getContextLength() - model.getMaxOutputTokens() - 6000);
        int perReport = Math.max(1500, budget / usable.size());

        StringBuilder user = new StringBuilder("# 博主信息\n");
        user.append("- 昵称：").append(creator.getNickname()).append('\n');
        if (creator.getTrackName() != null) {
            user.append("- 赛道：").append(creator.getTrackName()).append('\n');
        }
        if (creator.getSignature() != null && !creator.getSignature().isBlank()) {
            user.append("- 简介：").append(creator.getSignature().replace('\n', ' ')).append('\n');
        }
        user.append("- 粉丝：").append(creator.getFollowerCount()).append("，获赞：").append(creator.getTotalFavorited())
                .append("\n\n# 视频拆解报告（共 ").append(usable.size()).append(" 条）\n");
        int i = 1;
        for (Video v : usable) {
            String report = analyses.get(v.getId()).getContent();
            if (report.length() > perReport) {
                report = report.substring(0, perReport) + "\n…（报告过长已截断）";
            }
            user.append("\n---\n\n## 来源视频 ").append(i++).append("：").append(v.getTitle()).append('\n')
                    .append("- 发布：").append(v.getPublishTime() == null ? "未知" : v.getPublishTime().format(DATE))
                    .append("，点赞 ").append(v.getDiggCount()).append("，收藏 ").append(v.getCollectCount())
                    .append("，评论 ").append(v.getCommentCount()).append("\n\n").append(report).append('\n');
        }

        String focusLine = focus == null || focus.isBlank() ? "" : "- 本次提炼方向：" + focus.trim();
        LlmRequest req = LlmRequest.of(prompts.render(PromptTemplates.DISTILL, Map.of("focus_instruction", focusLine)))
                .text(user.toString());
        LlmResponse resp = llmClient.chat(LlmClient.connectionOf(model), req.onRetry(ctx::log));
        ctx.addTokens(resp.inputTokens(), resp.outputTokens());
        if (resp.truncated()) {
            ctx.log("注意：输出达到最大长度被截断，可在模型能力配置里调大「最大输出」");
        }
        ctx.checkCanceled();

        JsonNode meta = JsonUtils.lastFencedJson(resp.text());
        String content = JsonUtils.stripLastFencedJson(resp.text());
        Skill s = new Skill();
        s.setCreatorId(creator.getId());
        s.setName(com.zhishiku.common.util.TextLimits.label(meta != null && !meta.path("name").asText().isBlank()
                ? meta.path("name").asText() : firstHeading(content), 120));
        s.setDescription(meta == null ? "" : meta.path("description").asText(""));
        s.setTags(meta == null || !meta.path("tags").isArray() ? "[]" : JsonUtils.toJson(meta.path("tags")));
        s.setContent(content);
        s.setModelName(model.label());
        List<Long> sourceIds = usable.stream().map(Video::getId).toList();
        tx.executeWithoutResult(st -> {
            skillMapper.insert(s);
            skillMapper.insertSkillVideos(s.getId(), sourceIds);
        });
        ctx.log("已生成技能「" + s.getName() + "」，来源视频 " + sourceIds.size() + " 条");
        return s;
    }

    private static String firstHeading(String md) {
        for (String line : md.split("\n")) {
            if (line.startsWith("# ")) {
                return line.substring(2).replace("【", "").replace("】", "").trim();
            }
        }
        return "未命名技能";
    }

}
