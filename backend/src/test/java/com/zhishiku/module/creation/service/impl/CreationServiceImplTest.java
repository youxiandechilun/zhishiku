package com.zhishiku.module.creation.service.impl;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.creation.dto.CreateDTO;
import com.zhishiku.module.creation.entity.Creation;
import com.zhishiku.module.creation.mapper.CreationMapper;
import com.zhishiku.module.creation.vo.CreationVO;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmException;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreationServiceImplTest {

    @Mock
    CreationMapper creationMapper;
    @Mock
    SkillMapper skillMapper;
    @Mock
    LlmModelService modelService;
    @Mock
    LlmClient llmClient;

    CreationServiceImpl service;
    CreateDTO dto;
    ActiveModelVO model;

    @BeforeEach
    void setUp() {
        service = new CreationServiceImpl(creationMapper, skillMapper, modelService, llmClient,
                new PromptTemplates());
        dto = new CreateDTO();
        dto.setSkillId(7L);
        dto.setTopic("  测试选题  ");
        model = new ActiveModelVO();
        model.setProtocol("openai");
        model.setBaseUrl("https://example.com");
        model.setApiKey("test-key");
        model.setModelId("test-model");
        model.setMaxOutputTokens(1024);
        model.setTemperature(0.7);
    }

    @Test
    void createsAndPersistsContentUsingSkillAndRequest() {
        givenSkillAndModel();
        dto.setDuration(60);
        dto.setRequirement("  口语化  ");
        when(llmClient.chat(any(), any())).thenReturn(new LlmResponse("  # 生成文案\n  ", 100, 200, "stop"));
        CreationVO saved = new CreationVO();
        saved.setId(91L);
        doAnswer(invocation -> {
            invocation.<Creation>getArgument(0).setId(91L);
            return 1;
        }).when(creationMapper).insert(any());
        when(creationMapper.selectVOById(91L)).thenReturn(saved);

        assertThat(service.create(dto)).isSameAs(saved);

        var request = ArgumentCaptor.forClass(LlmRequest.class);
        verify(llmClient).chat(eq(LlmClient.connectionOf(model)), request.capture());
        assertThat(request.getValue().getSystem()).isNotBlank();
        assertThat(request.getValue().getParts()).singleElement().satisfies(part ->
                assertThat(part.text()).contains("# 技能内容", "- 选题：测试选题\n", "- 期望时长：约 60 秒\n",
                        "- 补充要求：口语化\n"));
        var creation = ArgumentCaptor.forClass(Creation.class);
        verify(creationMapper).insert(creation.capture());
        assertThat(creation.getValue().getSkillId()).isEqualTo(7L);
        assertThat(creation.getValue().getTopic()).isEqualTo("测试选题");
        assertThat(creation.getValue().getRequirement()).isEqualTo("  口语化  ");
        assertThat(creation.getValue().getContent()).isEqualTo("# 生成文案");
    }

    @Test
    void handlesMissingOptionalFields() {
        givenSkillAndModel();
        when(llmClient.chat(any(), any())).thenReturn(new LlmResponse("文案", 10, 20, "stop"));

        service.create(dto);

        var request = ArgumentCaptor.forClass(LlmRequest.class);
        verify(llmClient).chat(any(), request.capture());
        assertThat(request.getValue().getParts()).singleElement().satisfies(part ->
                assertThat(part.text()).contains("- 选题：测试选题\n").doesNotContain("期望时长", "补充要求"));
        var creation = ArgumentCaptor.forClass(Creation.class);
        verify(creationMapper).insert(creation.capture());
        assertThat(creation.getValue().getRequirement()).isEmpty();
    }

    @Test
    void rejectsMissingSkillBeforeCallingModelOrSaving() {
        when(modelService.requireActive()).thenReturn(model);

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(BizException.class).hasMessage("技能不存在");

        verifyNoInteractions(llmClient, creationMapper);
    }

    @Test
    void doesNotSaveWhenModelFails() {
        givenSkillAndModel();
        when(llmClient.chat(any(), any())).thenThrow(new LlmException(503, "模型暂不可用"));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(BizException.class).hasMessage("生成失败：模型暂不可用");

        verifyNoInteractions(creationMapper);
    }

    private void givenSkillAndModel() {
        SkillVO skill = new SkillVO();
        skill.setId(7L);
        skill.setContent("# 技能内容");
        when(skillMapper.selectVOById(7L)).thenReturn(skill);
        when(modelService.requireActive()).thenReturn(model);
    }
}
