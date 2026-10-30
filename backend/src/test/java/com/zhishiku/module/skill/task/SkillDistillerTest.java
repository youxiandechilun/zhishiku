package com.zhishiku.module.skill.task;

import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.video.entity.*;
import com.zhishiku.module.video.mapper.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SkillDistillerTest {
    @Test void fullDescriptionAndEscapedTagsSurviveLegacyDistillationWithoutBreakingNameEncoding() {
        var videos=mock(VideoMapper.class); var reports=mock(VideoAnalysisMapper.class); var skills=mock(SkillMapper.class);
        var llm=mock(LlmClient.class); var prompts=mock(PromptTemplates.class); var tx=mock(TransactionTemplate.class);
        var context=mock(TaskContext.class); var model=new ActiveModelVO(); model.setContextLength(128000); model.setMaxOutputTokens(4096);
        model.setProtocol("chat"); model.setModelId("test"); model.setTemperature(0.2); model.setDisplayName("模型".repeat(100));
        var creator=new CreatorVO(); creator.setId(1L); creator.setNickname("测试博主");
        var video=new Video(); video.setId(1L); video.setTitle("来源视频");
        var report=new VideoAnalysis(); report.setVideoId(1L); report.setContent("有效的分析报告");
        when(videos.selectByIds(List.of(1L))).thenReturn(List.of(video)); when(reports.selectByVideoIds(List.of(1L))).thenReturn(List.of(report));
        when(prompts.render(anyString(),anyMap())).thenReturn("提炼指令");
        String description="完整长简介📹\n".repeat(1000), tag="标签\"\\\n".repeat(200);
        var meta=JsonUtils.newObject().put("name","名".repeat(119)+"📹结尾").put("description",description);
        meta.putArray("tags").add(tag);
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("# 完整正文\n方法内容\n```json\n"+JsonUtils.toJson(meta)+"\n```",10,10,"stop"));
        doAnswer(inv->{Consumer<TransactionStatus> action=inv.getArgument(0);action.accept(mock(TransactionStatus.class));return null;}).when(tx).executeWithoutResult(any());
        doAnswer(inv->{((Skill)inv.getArgument(0)).setId(10L);return 1;}).when(skills).insert(any());
        Skill result=new SkillDistiller(videos,reports,skills,llm,prompts,tx).distill(context,model,creator,List.of(1L),"");
        assertThat(result.getDescription()).isEqualTo(description); assertThat(result.getName()).isEqualTo("名".repeat(119));
        assertThat(JsonUtils.toStringList(result.getTags())).containsExactly(tag);
        assertThat(result.getModelName()).isEqualTo(model.label()); verify(skills).insertSkillVideos(10L,List.of(1L));
    }
}
