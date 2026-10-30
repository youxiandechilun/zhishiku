package com.zhishiku.module.skill.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhishiku.common.constant.*;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.skill.dto.ComposeSkillDTO;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.service.SkillCompositionService;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.*;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.video.entity.*;
import com.zhishiku.module.video.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.stream.Collectors;

/** 可恢复的蒸馏流程：刷新作品 → 自动补齐分析 → 综合蒸馏。等待时不占线程。 */
@Component
@RequiredArgsConstructor
public class ComposeSkillHandler implements TaskHandler {
    private final SkillCompositionService composition;
    private final CompositionDistiller distiller;
    private final SkillMapper skills;
    private final VideoMapper videos;
    private final VideoAnalysisMapper analyses;
    private final CreatorMapper creators;
    private final TaskMapper taskMapper;
    private final TaskService tasks;
    private final TransactionTemplate tx;

    @Override public String type() { return TaskType.COMPOSE_SKILL; }

    @Override public void handle(TaskContext ctx) {
        Skill previous = skills.selectBySourceTaskId(ctx.getTask().getId());
        if (previous != null) { ctx.setResult(Map.of("skillId",previous.getId(),"name",previous.getName())); return; }
        ObjectNode state = (ObjectNode) ctx.payload();
        ComposeSkillDTO request = JsonUtils.MAPPER.convertValue(state.path("request"),ComposeSkillDTO.class);
        if (!state.has("resolvedVideoIds")) {
            if (Boolean.TRUE.equals(request.getRefreshLatest())) refreshCreator(ctx,state,request);
            if (!state.has("resolvedVideoIds")) {
                SkillCompositionService.Plan selected = composition.plan(request);
                state.set("resolvedVideoIds",JsonUtils.MAPPER.valueToTree(selected.videos().stream().map(Video::getId).toList()));
                checkpoint(ctx,state);
            }
        }
        request.setVideoScope("selected");
        request.setVideoIds(ids(state.path("resolvedVideoIds")));
        SkillCompositionService.Plan plan = composition.plan(request);
        List<Video> sourceVideos = plan.videos();
        if (!state.path("analysisPrepared").asBoolean(false)) {
            List<Map<String,Object>> dependencies = new ArrayList<>();
            for (JsonNode old : state.path("analysisDependencies")) dependencies.add(Map.of("videoId",old.path("videoId").asLong(),"taskId",old.path("taskId").asLong()));
            for (Video video : sourceVideos) {
                if (dependencies.stream().anyMatch(d -> Objects.equals(d.get("videoId"),video.getId()))) continue;
                ctx.checkCanceled();
                tx.executeWithoutResult(st -> {
                    activeParent(ctx);
                    Video current = videos.lockById(video.getId());
                    if (current == null) throw new IllegalStateException("来源视频已删除："+video.getId());
                    if (Status.DONE.equals(current.getAnalysisStatus()) && analyses.selectByVideoId(current.getId()) != null) return;
                    Task existing = taskMapper.selectActiveForVideo(current.getId());
                    if (existing != null) dependencies.add(Map.of("videoId",current.getId(),"taskId",existing.getId()));
                    else if (Boolean.TRUE.equals(request.getAutoAnalyze())) {
                        Long child = tasks.submit(TaskType.ANALYZE_VIDEO,"蒸馏材料分析「"+com.zhishiku.common.util.TitleUtils.shortTitle(current.getTitle())+"」",
                                current.getCreatorId(),current.getId(),Map.of("allowLongVideo",Boolean.TRUE.equals(request.getAllowLongVideos())));
                        videos.updateAnalysisStatus(List.of(current.getId()),Status.QUEUED);
                        dependencies.add(Map.of("videoId",current.getId(),"taskId",child));
                        addOwned(state,child);
                    }
                    // 每个依赖与检查点同一事务落库，重启时复用已经创建的任务。
                    state.set("analysisDependencies",JsonUtils.MAPPER.valueToTree(dependencies));
                    checkpoint(ctx,state);
                });
            }
            state.set("analysisDependencies",JsonUtils.MAPPER.valueToTree(dependencies));
            state.put("analysisPrepared",true);
            checkpoint(ctx,state);
        }
        List<Long> sourceIds = sourceVideos.stream().map(Video::getId).toList();
        Map<Long,VideoAnalysis> ready = sourceIds.isEmpty() ? Map.of() : analyses.selectByVideoIds(sourceIds).stream()
                .collect(Collectors.toMap(VideoAnalysis::getVideoId,a->a));
        List<Video> currentVideos = sourceIds.isEmpty() ? List.of() : videos.selectByIds(sourceIds);
        Set<Long> complete = currentVideos.stream().filter(v -> Status.DONE.equals(v.getAnalysisStatus()) && ready.containsKey(v.getId()))
                .map(Video::getId).collect(Collectors.toSet());
        boolean waiting = false;
        Map<Long,String> reasons = new LinkedHashMap<>();
        for (JsonNode dependency : state.path("analysisDependencies")) {
            Task child = taskMapper.selectById(dependency.path("taskId").asLong());
            if (child != null && List.of(Status.PENDING,Status.RUNNING).contains(child.getStatus())) waiting = true;
            else if (child == null || !Status.SUCCESS.equals(child.getStatus()))
                reasons.put(dependency.path("videoId").asLong(),child == null ? "分析任务已删除" : Objects.requireNonNullElse(child.getError(),"分析取消或失败"));
        }
        if (waiting) {
            stage(ctx,10 + (sourceIds.isEmpty()?0:55*complete.size()/sourceIds.size()),"准备蒸馏材料：分析完成 "+complete.size()+"/"+sourceIds.size()+" 条");
            throw new TaskDeferredException();
        }
        List<Long> missing = sourceIds.stream().filter(id -> !complete.contains(id)).toList();
        if (!missing.isEmpty() && !Boolean.TRUE.equals(request.getAllowPartial())) {
            throw new IllegalStateException("有 "+missing.size()+" 条材料未完成分析（视频 ID "+missing+"）。"
                    +(Boolean.TRUE.equals(request.getAutoAnalyze()) ? "请查看分析子任务后重试；也可新建任务选择允许部分材料继续。" : "请开启自动分析或重新选择视频。"));
        }
        List<Video> usable = sourceVideos.stream().filter(v->complete.contains(v.getId())).toList();
        if (usable.isEmpty() && plan.skills().isEmpty()) throw new IllegalStateException("没有可用的视频报告或来源 Skill，无法蒸馏");
        List<Map<String,Object>> missingInfo = missing.stream().map(id -> Map.<String,Object>of("videoId",id,"reason",reasons.getOrDefault(id,"尚未分析完成"))).toList();
        stage(ctx,70,"综合蒸馏 "+usable.size()+" 条视频 + "+plan.skills().size()+" 份 Skill");
        Skill result = distiller.distill(ctx,request,new SkillCompositionService.Plan(usable,plan.skills(),plan.targetName(),plan.directions()),
                sourceVideos.size(),missingInfo);
        ctx.setResult(Map.of("skillId",result.getId(),"name",result.getName(),"scope",result.getScope(),
                "usedVideos",usable.size(),"sourceSkills",plan.skills().size(),"missingVideos",missing.size()));
    }

    private void refreshCreator(TaskContext ctx,ObjectNode state,ComposeSkillDTO dto) {
        if (!state.has("fetchTaskId")) {
            java.util.concurrent.atomic.AtomicBoolean waitForLargerFetch = new java.util.concurrent.atomic.AtomicBoolean(false);
            tx.executeWithoutResult(st -> {
                activeParent(ctx);
                Task existing = taskMapper.selectActiveFetch(dto.getCreatorId());
                if (existing != null && JsonUtils.parse(existing.getPayload()==null?"{}":existing.getPayload()).path("count").asInt(30)<dto.getCount()) {
                    waitForLargerFetch.set(true); return;
                }
                Long id;
                if (existing != null) id = existing.getId();
                else {
                    id = tasks.submit(TaskType.FETCH_CREATOR,"蒸馏前更新博主最新作品",dto.getCreatorId(),null,
                            Map.of("count",dto.getCount(),"popularCount",0));
                    creators.updateFetchStatus(dto.getCreatorId(),Status.PENDING);
                    addOwned(state,id);
                }
                state.put("fetchTaskId",id); checkpoint(ctx,state);
            });
            if (waitForLargerFetch.get()) {
                stage(ctx,3,"等待当前作品拉取完成，再更新所需的最新 "+dto.getCount()+" 条");
                throw new TaskDeferredException();
            }
        }
        Task child = taskMapper.selectById(state.path("fetchTaskId").asLong());
        if (child == null) throw new IllegalStateException("更新作品的任务已删除，请重试");
        if (List.of(Status.PENDING,Status.RUNNING).contains(child.getStatus())) {
            stage(ctx,5,"更新博主作品后选取最新 "+dto.getCount()+" 条"); throw new TaskDeferredException();
        }
        if (!Status.SUCCESS.equals(child.getStatus())) throw new IllegalStateException("更新最新作品失败："+child.getError());
        JsonNode result=JsonUtils.parse(child.getResult()==null?"{}":child.getResult());
        if (result.path("videoIds").isArray()) {
            List<Long> fetchedIds=ids(result.path("videoIds"));
            List<Video> fetched=fetchedIds.isEmpty()?List.of():videos.selectByIds(fetchedIds);
            List<Long> latest=fetched.stream().sorted(Comparator.comparing(Video::getPublishTime,
                            Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Video::getId,Comparator.reverseOrder()))
                    .limit(dto.getCount()).map(Video::getId).toList();
            state.set("resolvedVideoIds",JsonUtils.MAPPER.valueToTree(latest)); checkpoint(ctx,state);
        }
    }
    private void activeParent(TaskContext ctx) {
        Task parent = taskMapper.lockById(ctx.getTask().getId());
        if (parent == null || Status.CANCELED.equals(parent.getStatus())) throw new TaskCanceledException();
        ctx.checkCanceled();
    }
    private void checkpoint(TaskContext ctx,ObjectNode state) {
        String json = JsonUtils.toJson(state); taskMapper.updatePayload(ctx.getTask().getId(),json); ctx.getTask().setPayload(json);
    }
    private static void addOwned(ObjectNode state,Long id) {
        if (!state.has("ownedTaskIds")) state.putArray("ownedTaskIds");
        ((com.fasterxml.jackson.databind.node.ArrayNode)state.get("ownedTaskIds")).add(id);
    }
    private static List<Long> ids(JsonNode nodes) { List<Long> out=new ArrayList<>(); nodes.forEach(n->out.add(n.asLong())); return out; }
    private static void stage(TaskContext ctx,int progress,String text) {
        if (!text.equals(ctx.getTask().getStage())) { ctx.progress(progress,text); ctx.getTask().setStage(text); }
    }
}
