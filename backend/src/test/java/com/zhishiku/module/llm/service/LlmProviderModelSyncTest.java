package com.zhishiku.module.llm.service;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.entity.*;
import com.zhishiku.module.llm.mapper.*;
import com.zhishiku.module.llm.service.impl.LlmProviderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LlmProviderModelSyncTest {
    final LlmProviderMapper providers=mock(LlmProviderMapper.class);
    final LlmModelMapper models=mock(LlmModelMapper.class);
    final LlmClient llm=mock(LlmClient.class);
    final LlmProviderServiceImpl service=new LlmProviderServiceImpl(providers,models,llm);

    @BeforeEach void setup() {
        LlmProvider provider=new LlmProvider(); provider.setId(1L); provider.setProtocol("chat");
        provider.setBaseUrl("https://provider.example"); provider.setApiKey("test-only");
        when(providers.selectById(1L)).thenReturn(provider);
    }

    @Test void specifiedModelsRemainLimitedToTheRequestedModelWithoutFetchingOtherModels() {
        providers.selectById(1L).setModelFilter("[\"qwen3.8-omni-flash\"]");
        when(models.insert(any())).thenReturn(1);
        assertThat(service.syncModels(1L)).isEqualTo(1);
        var capture=ArgumentCaptor.forClass(LlmModel.class); verify(models).insert(capture.capture());
        assertThat(capture.getValue().getModelId()).isEqualTo("qwen3.8-omni-flash");
        verify(llm,never()).listModels(any());
    }

    @Test void acceptsCompleteLongModelIdentifierAndDisplayName() {
        String id="m".repeat(512), name="模型名称".repeat(100);
        when(llm.listModels(any())).thenReturn(List.of(new RemoteModel(id,name,null)));
        when(models.insert(any())).thenReturn(1);
        assertThat(service.syncModels(1L)).isEqualTo(1);
        var capture=ArgumentCaptor.forClass(LlmModel.class); verify(models).insert(capture.capture());
        assertThat(capture.getValue().getModelId()).isEqualTo(id); assertThat(capture.getValue().getDisplayName()).isEqualTo(name);
    }

    @Test void rejectsOversizedIdentifierBeforeDatabaseWriteInsteadOfSilentlyTruncatingIt() {
        when(llm.listModels(any())).thenReturn(List.of(new RemoteModel("m".repeat(513),"测试模型",null)));
        assertThatThrownBy(()->service.syncModels(1L)).isInstanceOf(BizException.class).hasMessageContaining("512");
        verify(models,never()).insert(any());
    }

    @Test void onlyDuplicateModelsAreIgnoredAndOtherDataErrorsRemainVisible() {
        when(llm.listModels(any())).thenReturn(List.of(new RemoteModel("test-model","测试模型",null)));
        when(models.insert(any())).thenThrow(new DuplicateKeyException("duplicate"));
        assertThat(service.syncModels(1L)).isZero();
        doThrow(new DataIntegrityViolationException("invalid data")).when(models).insert(any());
        assertThatThrownBy(()->service.syncModels(1L)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
