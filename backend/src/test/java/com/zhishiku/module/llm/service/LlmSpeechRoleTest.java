package com.zhishiku.module.llm.service;

import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.mapper.LlmModelMapper;
import com.zhishiku.module.llm.service.impl.LlmModelServiceImpl;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LlmSpeechRoleTest {
    final LlmModelMapper mapper=mock(LlmModelMapper.class);
    final LlmClient llm=mock(LlmClient.class);
    final LlmModelServiceImpl service=new LlmModelServiceImpl(mapper,llm);

    @Test void selectingSpeechDoesNotReplaceTheVisionModelAndNeedsAudioCapability() {
        ActiveModelVO model=new ActiveModelVO(); model.setSupportsVision(false); model.setSupportsAudio(true); model.setProtocol("chat");
        when(mapper.selectWithProvider(2L)).thenReturn(model);
        ProtocolAdapter adapter=mock(ProtocolAdapter.class); when(adapter.supportsAudioInput()).thenReturn(true); when(llm.adapter("chat")).thenReturn(adapter);
        service.activateAudio(2L);
        verify(mapper).clearActiveAudio(); verify(mapper).setActiveAudio(2L); verify(mapper,never()).clearActive();
        model.setSupportsAudio(false);
        assertThatThrownBy(()->service.activateAudio(2L)).hasMessageContaining("测试音频");
    }

    @Test void selectingVisionAndDisablingSpeechKeepTheOtherRoleIntact() {
        LlmModel model=new LlmModel(); model.setSupportsVision(true); when(mapper.selectById(1L)).thenReturn(model);
        service.activate(1L); verify(mapper).clearActive(); verify(mapper,never()).clearActiveAudio();
        service.deactivateAudio(); verify(mapper).clearActiveAudio(); verify(mapper,never()).setActiveAudio(anyLong());
    }

    @Test void speechDisplayNeverReturnsTheProviderSecret() {
        ActiveModelVO model=new ActiveModelVO(); model.setApiKey("test-only-secret"); when(mapper.selectActiveAudio()).thenReturn(model);
        assertThat(service.getActiveAudioForDisplay().getApiKey()).isNull();
    }
}
