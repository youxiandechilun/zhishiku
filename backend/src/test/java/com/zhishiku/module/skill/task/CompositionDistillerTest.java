package com.zhishiku.module.skill.task;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.dto.ComposeSkillDTO;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.service.SkillCompositionService;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import org.junit.jupiter.api.*;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CompositionDistillerTest {
    final SkillMapper skills=mock(SkillMapper.class);
    final VideoAnalysisMapper analyses=mock(VideoAnalysisMapper.class);
    final CreatorMapper creators=mock(CreatorMapper.class);
    final LlmModelService models=mock(LlmModelService.class);
    final LlmClient llm=mock(LlmClient.class);
    final PromptTemplates prompts=mock(PromptTemplates.class);
    final TransactionTemplate tx=mock(TransactionTemplate.class);
    final TaskMapper tasks=mock(TaskMapper.class);
    final TaskContext ctx=mock(TaskContext.class);
    final CompositionDistiller distiller=new CompositionDistiller(skills,analyses,creators,models,llm,prompts,tx,tasks);
    final ComposeSkillDTO request=new ComposeSkillDTO();
    final ActiveModelVO model=new ActiveModelVO();
    @BeforeEach void setup() {
        model.setContextLength(256000);model.setMaxOutputTokens(64000);model.setProtocol("chat");model.setModelId("test");model.setTemperature(0.2);
        when(models.requireActive()).thenReturn(model);when(prompts.render("compose")).thenReturn("综合蒸馏");
        request.setScope("fusion");Task parent=new Task();parent.setId(100L);parent.setStatus(Status.RUNNING);
        when(ctx.getTask()).thenReturn(parent);when(tasks.lockById(100L)).thenReturn(parent);
        doAnswer(inv->{Consumer<TransactionStatus> action=inv.getArgument(0);action.accept(mock(TransactionStatus.class));return null;}).when(tx).executeWithoutResult(any());
        doAnswer(inv->{((Skill)inv.getArgument(0)).setId(50L);return 1;}).when(skills).insert(any());
    }
    SkillVO source(long id,String content) { SkillVO s=new SkillVO();s.setId(id);s.setScope("creator");s.setCreatorId(id);s.setTrackId(id);s.setName("来源"+id);s.setContent(content);return s; }
    LlmResponse finalReply() { return new LlmResponse("# 融合 Skill\n全维度方法\n```json\n{\"name\":\"融合方法\",\"description\":\"完整方法\",\"tags\":[\"多维度\"]}\n```",30,40,"stop"); }
    @Test void crossTrackFusionStoresDirectSourceEdgesAndDeduplicatedVideoEvidence() {
        SkillVO a=source(1,"拍摄与钩子"),b=source(2,"互动与结构");
        Video evidence=new Video();evidence.setId(3L);
        when(skills.selectVideosBySkillId(1L)).thenReturn(List.of(evidence));when(skills.selectVideosBySkillId(2L)).thenReturn(List.of(evidence));
        when(llm.chat(any(),any())).thenReturn(finalReply());
        Skill result=distiller.distill(ctx,request,new SkillCompositionService.Plan(List.of(),List.of(a,b),"自由融合",SkillCompositionService.DEFAULT_DIRECTIONS),0,List.of());
        assertThat(result.getScope()).isEqualTo("fusion");assertThat(result.getCreatorId()).isNull();assertThat(result.getTrackId()).isNull();
        verify(skills).insertSkillVideos(50L,List.of(3L));verify(skills).insertSkillSource(50L,a);verify(skills).insertSkillSource(50L,b);
        var snapshot=JsonUtils.parse(result.getSourceSnapshot());assertThat(snapshot.path("sourceSkillCount").asInt()).isEqualTo(2);
        assertThat(snapshot.path("linkedVideoCount").asInt()).isEqualTo(1);assertThat(snapshot.path("directions").size()).isEqualTo(8);
        verify(tasks).finish(eq(100L),eq(Status.SUCCESS),isNull(),anyString());
    }
    @Test void largeMaterialIsSummarizedInBatchesBeforeFinalComposition() {
        model.setContextLength(24000);model.setMaxOutputTokens(4096);
        SkillVO a=source(1,"甲".repeat(8000)),b=source(2,"乙".repeat(8000));
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("[S1] 各方向归纳",10,10,"stop"),
                new LlmResponse("[S2] 各方向归纳",10,10,"stop"),finalReply());
        distiller.distill(ctx,request,new SkillCompositionService.Plan(List.of(),List.of(a,b),"自由融合",SkillCompositionService.DEFAULT_DIRECTIONS),0,List.of());
        verify(llm,times(3)).chat(any(),any());
    }
    @Test void truncatedOutputNeverCreatesAnIncompleteSkill() {
        SkillVO a=source(1,"完整来源");when(llm.chat(any(),any())).thenReturn(new LlmResponse("# 不完整",10,10,"length"));
        assertThatThrownBy(()->distiller.distill(ctx,request,new SkillCompositionService.Plan(List.of(),List.of(a),"自由融合",SkillCompositionService.DEFAULT_DIRECTIONS),0,List.of()))
                .hasMessageContaining("未保存不完整产物");
        verify(skills,never()).insert(any());verify(tasks,never()).finish(anyLong(),anyString(),any(),any());
    }
    @Test void fullDescriptionIsPreservedAndConciseNameNeverSplitsAnEmoji() {
        SkillVO a=source(1,"完整来源"); String description="长简介📹\n".repeat(1000);
        var meta=JsonUtils.newObject().put("name","名".repeat(127)+"📹后缀").put("description",description);
        meta.putArray("tags").add("正常标签");
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("# 综合方法\n完整正文\n```json\n"+JsonUtils.toJson(meta)+"\n```",10,10,"stop"));
        Skill result=distiller.distill(ctx,request,new SkillCompositionService.Plan(List.of(),List.of(a),"自由融合",SkillCompositionService.DEFAULT_DIRECTIONS),0,List.of());
        assertThat(result.getDescription()).isEqualTo(description);
        assertThat(result.getName()).isEqualTo("名".repeat(127));
    }
}
