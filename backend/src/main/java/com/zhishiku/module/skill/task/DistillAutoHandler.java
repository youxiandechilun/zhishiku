package com.zhishiku.module.skill.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.task.executor.TaskCanceledException;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.executor.TaskHandler;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.entity.VideoAnalysis;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 按主题自动分组：先让模型把已分析的视频分组，再逐组提炼技能
 */
@Component
@RequiredArgsConstructor
public class DistillAutoHandler implements TaskHandler {

    private static final int MAX_GROUPS = 6;
    private static final int MAX_PER_GROUP = 8;
    /** 视频数不超过这个值时不分组，直接提炼一项 */
    private static final int SINGLE_GROUP_THRESHOLD = 3;

    private final CreatorMapper creatorMapper;
    private final VideoMapper videoMapper;
    private final VideoAnalysisMapper analysisMapper;
    private final LlmModelService modelService;
    private final LlmClient llmClient;
    private final PromptTemplates prompts;
    private final SkillDistiller distiller;

    @Override
    public String type() {
        return TaskType.DISTILL_AUTO;
    }

    @Override
    public void handle(TaskContext ctx) {
        CreatorVO creator = creatorMapper.selectVOById(ctx.getTask().getCreatorId());
        if (creator == null) {
            throw new TaskCanceledException();
        }
        ActiveModelVO model = modelService.requireActive();
        String focus = ctx.payload().path("focus").asText("");
        List<Long> ids = videoMapper.selectIdsByCreator(creator.getId(), List.of(Status.DONE));
        if (ids.isEmpty()) {
            throw new IllegalStateException("该博主还没有分析完成的视频");
        }

        List<Group> groups;
        if (ids.size() <= SINGLE_GROUP_THRESHOLD) {
            groups = List.of(new Group("", ids));
        } else {
            ctx.progress(5, "按主题给 " + ids.size() + " 条视频分组");
            groups = cluster(ctx, model, ids);
            groups.forEach(g -> ctx.log("分组「" + g.theme + "」：" + g.videoIds.size() + " 条视频"));
        }

        List<Map<String, Object>> created = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            ctx.progress(15 + 80 * i / groups.size(),
                    "提炼第 " + (i + 1) + "/" + groups.size() + " 项技能" + (g.theme.isBlank() ? "" : "：" + g.theme));
            String f = g.theme.isBlank() ? focus : (focus.isBlank() ? "" : focus + "；") + "围绕「" + g.theme + "」";
            try {
                Skill s = distiller.distill(ctx, model, creator, g.videoIds, f);
                created.add(Map.of("skillId", s.getId(), "name", s.getName()));
            } catch (TaskCanceledException e) {
                throw e;
            } catch (RuntimeException e) {
                // 单组失败不影响其他组
                ctx.log("分组「" + g.theme + "」提炼失败：" + e.getMessage());
            }
        }
        if (created.isEmpty()) {
            throw new IllegalStateException("所有分组都提炼失败，请查看日志");
        }
        ctx.setResult(Map.of("skills", created));
    }

    private List<Group> cluster(TaskContext ctx, ActiveModelVO model, List<Long> ids) {
        Map<Long, VideoAnalysis> analyses = analysisMapper.selectByVideoIds(ids).stream()
                .collect(Collectors.toMap(VideoAnalysis::getVideoId, Function.identity()));
        StringBuilder sb = new StringBuilder("# 视频列表\n");
        for (Video v : videoMapper.selectByIds(ids)) {
            VideoAnalysis a = analyses.get(v.getId());
            if (a == null) {
                continue;
            }
            sb.append("\n- 编号 ").append(v.getId())
                    .append("｜标题：").append(v.getTitle().replace('\n', ' '))
                    .append("｜主题：").append(a.getTopic())
                    .append("｜总结：").append(a.getSummary())
                    .append("｜标签：").append(String.join("、", JsonUtils.toStringList(a.getTags())))
                    .append("｜点赞：").append(v.getDiggCount())
                    .append("｜结构：").append(structureOf(a.getContent()));
        }
        String system = prompts.render(PromptTemplates.CLUSTER,
                Map.of("max_groups", MAX_GROUPS, "max_per_group", MAX_PER_GROUP));
        LlmResponse resp = llmClient.chat(LlmClient.connectionOf(model),
                LlmRequest.of(system).text(sb.toString()).maxTokens(4000).onRetry(ctx::log));
        ctx.addTokens(resp.inputTokens(), resp.outputTokens());

        JsonNode json = JsonUtils.lastFencedJson(resp.text());
        if (json == null) {
            try {
                json = JsonUtils.parse(resp.text().trim());
            } catch (RuntimeException e) {
                json = null;
            }
        }
        Set<Long> valid = new LinkedHashSet<>(analyses.keySet());
        List<Group> groups = new ArrayList<>();
        if (json != null) {
            for (JsonNode g : json.path("groups")) {
                List<Long> vids = new ArrayList<>();
                g.path("video_ids").forEach(n -> {
                    long id = n.asLong();
                    if (valid.contains(id) && !vids.contains(id) && vids.size() < MAX_PER_GROUP) {
                        vids.add(id);
                    }
                });
                if (!vids.isEmpty()) {
                    groups.add(new Group(g.path("theme").asText("未命名方向"), vids));
                }
                if (groups.size() >= MAX_GROUPS) {
                    break;
                }
            }
        }
        if (groups.isEmpty()) {
            ctx.log("模型没有返回有效分组，改为整体提炼");
            groups.add(new Group("", new ArrayList<>(valid).subList(0, Math.min(MAX_PER_GROUP, valid.size()))));
        }
        return groups;
    }

    /** 从报告「内容结构」一节里取最后一行作为结构公式摘要 */
    private static String structureOf(String content) {
        int idx = content.indexOf("## 3.");
        if (idx < 0) {
            return "";
        }
        int end = content.indexOf("## 4.", idx);
        String section = content.substring(idx, end < 0 ? Math.min(content.length(), idx + 800) : end).trim();
        String[] lines = section.split("\n");
        String last = lines[lines.length - 1].replaceAll("[#*|>]", "").trim();
        return last.length() > 120 ? last.substring(0, 120) : last;
    }

    private record Group(String theme, List<Long> videoIds) {
    }
}
