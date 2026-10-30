package com.zhishiku.module.skill.task;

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
import org.junit.jupiter.api.*;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComposeSkillHandlerTest {
    final SkillCompositionService composition=mock(SkillCompositionService.class);
    final CompositionDistiller distiller=mock(CompositionDistiller.class);
    final SkillMapper skills=mock(SkillMapper.class);
    final VideoMapper videos=mock(VideoMapper.class);
    final VideoAnalysisMapper analyses=mock(VideoAnalysisMapper.class);
    final CreatorMapper creators=mock(CreatorMapper.class);
    final TaskMapper tasks=mock(TaskMapper.class);
    final TaskService taskService=mock(TaskService.class);
    final TransactionTemplate tx=mock(TransactionTemplate.class);
    final ComposeSkillHandler handler=new ComposeSkillHandler(composition,distiller,skills,videos,analyses,creators,tasks,taskService,tx);
    final Task parent=new Task();
    final ComposeSkillDTO request=new ComposeSkillDTO();
    TaskContext ctx;
    @BeforeEach void setup() {
        parent.setId(100L);parent.setStatus(Status.RUNNING);request.setCreatorId(1L);request.setRefreshLatest(false);
        when(tasks.selectById(100L)).thenReturn(parent);when(tasks.lockById(100L)).thenReturn(parent);
        ctx=new TaskContext(parent,tasks);
        doAnswer(inv->{ Consumer<TransactionStatus> action=inv.getArgument(0);action.accept(mock(TransactionStatus.class));return null; }).when(tx).executeWithoutResult(any());
        Skill result=new Skill();result.setId(50L);result.setName("综合 Skill");result.setScope("creator");
        when(distiller.distill(any(),any(),any(),anyInt(),anyList())).thenReturn(result);
    }
    Video video(long id,String status) { Video v=new Video();v.setId(id);v.setCreatorId(1L);v.setTitle("作品"+id);v.setAnalysisStatus(status);return v; }
    VideoAnalysis report(long id) { VideoAnalysis a=new VideoAnalysis();a.setVideoId(id);a.setContent("完整报告");return a; }
    Task child(long id,String status) {Task t=new Task();t.setId(id);t.setStatus(status);when(tasks.selectById(id)).thenReturn(t);return t;}
    ObjectNode state(List<Video> selected,boolean prepared) {
        ObjectNode state=JsonUtils.newObject();state.set("request",JsonUtils.MAPPER.valueToTree(request));
        state.set("resolvedVideoIds",JsonUtils.MAPPER.valueToTree(selected.stream().map(Video::getId).toList()));
        if(prepared) state.put("analysisPrepared",true);
        when(composition.plan(any())).thenReturn(new SkillCompositionService.Plan(selected,List.of(),"甲博主",SkillCompositionService.DEFAULT_DIRECTIONS));
        when(videos.selectByIds(selected.stream().map(Video::getId).toList())).thenReturn(selected);
        selected.forEach(v->when(videos.lockById(v.getId())).thenReturn(v));return state;
    }
    void save(ObjectNode state) { parent.setPayload(JsonUtils.toJson(state)); }

    @Test void reusesCompletedReportsWithoutCreatingAnalysisTasks() {
        Video v=video(3,Status.DONE);ObjectNode state=state(List.of(v),false);save(state);
        var a=report(3);when(analyses.selectByVideoId(3L)).thenReturn(a);when(analyses.selectByVideoIds(List.of(3L))).thenReturn(List.of(a));
        handler.handle(ctx);
        verify(taskService,never()).submit(any(),any(),any(),any(),any());
        assertThat(ctx.payload().path("analysisPrepared").asBoolean()).isTrue();
        assertThat(((Map<?,?>)ctx.getResult()).containsKey("skillId")).isTrue();
    }
    @Test void queuesMissingAnalysisOnceAndReleasesTheThreadWhileWaiting() {
        Video v=video(3,Status.NONE);save(state(List.of(v),false));child(201,Status.PENDING);
        when(taskService.submit(eq(TaskType.ANALYZE_VIDEO),anyString(),eq(1L),eq(3L),any())).thenReturn(201L);
        assertThatThrownBy(()->handler.handle(ctx)).isInstanceOf(TaskDeferredException.class);
        assertThatThrownBy(()->handler.handle(ctx)).isInstanceOf(TaskDeferredException.class);
        verify(taskService,times(1)).submit(eq(TaskType.ANALYZE_VIDEO),anyString(),eq(1L),eq(3L),any());
        assertThat(ctx.payload().path("ownedTaskIds").get(0).asLong()).isEqualTo(201L);
        verifyNoInteractions(distiller);
    }
    @Test void resumesAnInterruptedDependencyPreparationWithoutDroppingRemainingVideos() {
        Video a=video(3,Status.NONE),b=video(4,Status.NONE);ObjectNode state=state(List.of(a,b),false);
        state.set("analysisDependencies",JsonUtils.MAPPER.valueToTree(List.of(Map.of("videoId",3L,"taskId",201L))));save(state);
        child(201,Status.RUNNING);child(202,Status.PENDING);
        when(taskService.submit(eq(TaskType.ANALYZE_VIDEO),anyString(),eq(1L),eq(4L),any())).thenReturn(202L);
        assertThatThrownBy(()->handler.handle(ctx)).isInstanceOf(TaskDeferredException.class);
        verify(videos,never()).lockById(3L);verify(videos).lockById(4L);
        assertThat(ctx.payload().path("analysisDependencies").size()).isEqualTo(2);
    }
    @Test void doesNotClaimACompleteSkillWhenAnySelectedAnalysisFailed() {
        Video v=video(3,Status.FAILED);ObjectNode state=state(List.of(v),true);
        state.set("analysisDependencies",JsonUtils.MAPPER.valueToTree(List.of(Map.of("videoId",3L,"taskId",201L))));save(state);child(201,Status.FAILED);
        assertThatThrownBy(()->handler.handle(ctx)).hasMessageContaining("有 1 条材料未完成分析");
        verifyNoInteractions(distiller);
    }
    @Test void partialModePassesAnExplicitMissingMaterialListIntoDistillation() {
        request.setAllowPartial(true);Video a=video(3,Status.DONE),b=video(4,Status.FAILED);ObjectNode state=state(List.of(a,b),true);save(state);
        when(analyses.selectByVideoIds(List.of(3L,4L))).thenReturn(List.of(report(3)));
        handler.handle(ctx);
        verify(distiller).distill(eq(ctx),any(),argThat(plan->plan.videos().size()==1),eq(2),argThat(missing->missing.size()==1 && missing.get(0).get("videoId").equals(4L)));
    }
    @Test void previouslyCompletedOutputMakesRecoveryIdempotent() {
        Skill result=new Skill();result.setId(50L);result.setName("已完成");when(skills.selectBySourceTaskId(100L)).thenReturn(result);
        handler.handle(ctx);verifyNoInteractions(composition,distiller,taskService);
    }
    @Test void waitsForTheRefreshBeforeFreezingLatestVideoIds() {
        request.setRefreshLatest(true);ObjectNode state=JsonUtils.newObject();state.set("request",JsonUtils.MAPPER.valueToTree(request));save(state);
        when(taskService.submit(eq(TaskType.FETCH_CREATOR),anyString(),eq(1L),isNull(),any())).thenReturn(201L);child(201,Status.PENDING);
        assertThatThrownBy(()->handler.handle(ctx)).isInstanceOf(TaskDeferredException.class);
        assertThat(ctx.payload().has("resolvedVideoIds")).isFalse();verifyNoInteractions(composition);
    }
    @Test void usesFreshlyFetchedIdsRatherThanSelectingStaleRemovedPostsFromTheDatabase() {
        request.setRefreshLatest(true);
        Video newest=video(8,Status.DONE);newest.setPublishTime(java.time.LocalDateTime.of(2026,10,21,12,0));
        ObjectNode state=state(List.of(newest),false);state.remove("resolvedVideoIds");state.put("fetchTaskId",201L);save(state);
        Task fetched=child(201,Status.SUCCESS);fetched.setResult("{\"videoIds\":[8]}");
        var a=report(8);when(analyses.selectByVideoId(8L)).thenReturn(a);when(analyses.selectByVideoIds(List.of(8L))).thenReturn(List.of(a));
        handler.handle(ctx);
        assertThat(ctx.payload().path("resolvedVideoIds").get(0).asLong()).isEqualTo(8L);
        verify(taskService,never()).submit(any(),any(),any(),any(),any());
    }
    @Test void aSmallerActiveFetchDoesNotSilentlyReduceTheRequestedThirtyVideos() {
        request.setRefreshLatest(true);ObjectNode state=JsonUtils.newObject();state.set("request",JsonUtils.MAPPER.valueToTree(request));save(state);
        Task smaller=new Task();smaller.setId(201L);smaller.setPayload("{\"count\":10}");when(tasks.selectActiveFetch(1L)).thenReturn(smaller);
        assertThatThrownBy(()->handler.handle(ctx)).isInstanceOf(TaskDeferredException.class);
        assertThat(ctx.payload().has("fetchTaskId")).isFalse();verifyNoInteractions(composition);
    }
}
