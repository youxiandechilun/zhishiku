package com.zhishiku.module.llm.service.impl;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmException;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.client.AudioRecognition;
import org.springframework.core.io.ClassPathResource;
import com.zhishiku.module.llm.dto.ModelDTO;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.mapper.LlmModelMapper;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.llm.vo.ModelTestVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LlmModelServiceImpl implements LlmModelService {

    private final LlmModelMapper modelMapper;
    private final LlmClient llmClient;

    @Override
    public List<LlmModel> listByProvider(Long providerId, String keyword) {
        return modelMapper.selectByProviderId(providerId, keyword);
    }

    @Override
    public void update(ModelDTO dto) {
        BizException.notNull(modelMapper.selectById(dto.getId()), "模型不存在");
        LlmModel m = new LlmModel();
        m.setId(dto.getId());
        m.setDisplayName(dto.getDisplayName());
        m.setSupportsVision(dto.getSupportsVision());
        m.setSupportsAudio(dto.getSupportsAudio());
        m.setContextLength(dto.getContextLength());
        m.setMaxOutputTokens(dto.getMaxOutputTokens());
        m.setMaxImages(dto.getMaxImages());
        m.setTemperature(dto.getTemperature());
        modelMapper.update(m);
    }

    @Override
    public void delete(List<Long> ids) {
        modelMapper.deleteByIds(ids);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void activate(Long id) {
        LlmModel m = BizException.notNull(modelMapper.selectById(id), "模型不存在");
        BizException.isTrue(Boolean.TRUE.equals(m.getSupportsVision()),
                "视频分析需要看图能力，请先在能力配置里确认该模型「支持图片」");
        modelMapper.clearActive();
        modelMapper.setActive(id);
    }

    @Override
    public ModelTestVO test(Long id) {
        ActiveModelVO m = BizException.notNull(modelMapper.selectWithProvider(id), "模型不存在");
        long start = System.currentTimeMillis();
        try {
            LlmResponse r = llmClient.chat(LlmClient.connectionOf(m),
                    LlmRequest.of(null).text("请只回复四个字：连接成功").maxTokens(1000));
            return new ModelTestVO(true, "模型回复：" + abbreviate(r.text()), System.currentTimeMillis() - start);
        } catch (LlmException e) {
            return new ModelTestVO(false, e.getMessage(), System.currentTimeMillis() - start);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void activateAudio(Long id) {
        ActiveModelVO m = BizException.notNull(modelMapper.selectWithProvider(id), "模型不存在");
        BizException.isTrue(Boolean.TRUE.equals(m.getSupportsAudio()), "请先通过「测试音频」，确认该模型能实际转写语音");
        BizException.isTrue(llmClient.adapter(m.getProtocol()).supportsAudioInput(), "当前协议不支持音频输入");
        modelMapper.clearActiveAudio();
        modelMapper.setActiveAudio(id);
    }

    @Override public void deactivateAudio() { modelMapper.clearActiveAudio(); }
    @Override public ActiveModelVO getActiveAudio() { return modelMapper.selectActiveAudio(); }
    @Override public ActiveModelVO getActiveAudioForDisplay() {
        ActiveModelVO m = modelMapper.selectActiveAudio();
        if (m != null) m.setApiKey(null);
        return m;
    }

    @Override
    public ModelTestVO testAudio(Long id) {
        ActiveModelVO m = BizException.notNull(modelMapper.selectWithProvider(id), "模型不存在");
        BizException.isTrue(llmClient.adapter(m.getProtocol()).supportsAudioInput(), "当前协议不支持原生音频输入");
        long start = System.currentTimeMillis();
        LlmModel upd = new LlmModel();
        upd.setId(id);
        try {
            String b64;
            try (var input = new ClassPathResource("audio/recognition-check.wav").getInputStream()) {
                b64 = Base64.getEncoder().encodeToString(input.readAllBytes());
            }
            LlmResponse r = llmClient.chat(LlmClient.connectionOf(m), LlmRequest.of(null)
                    .text("只转录这段语音的原话，包含数字。不要推测、不要补写。无法听到音频就明确说明。")
                    .audio(b64, "wav")
                    .maxTokens(1000));
            boolean recognized = AudioRecognition.passes(r.text());
            upd.setSupportsAudio(recognized);
            modelMapper.update(upd);
            return new ModelTestVO(recognized, (recognized ? "语音转写核对通过，已启用音频。" :
                    "语音转写核对未通过，已关闭音频标记；接口接受请求不等于能识别语音。") + "模型回复：" + abbreviate(r.text()),
                    System.currentTimeMillis() - start);
        } catch (LlmException e) {
            upd.setSupportsAudio(false);
            modelMapper.update(upd);
            return new ModelTestVO(false, "不支持音频（已取消勾选），分析时将只看画面和字幕。接口返回：" + e.getMessage(),
                    System.currentTimeMillis() - start);
        } catch (Exception e) {
            return new ModelTestVO(false, "测试失败：" + e.getMessage(), System.currentTimeMillis() - start);
        }
    }

    @Override
    public ActiveModelVO requireActive() {
        return BizException.notNull(modelMapper.selectActive(), "还没有启用模型，请先到「模型管理」启用一个带视觉能力的模型");
    }

    @Override
    public ActiveModelVO getActiveForDisplay() {
        ActiveModelVO m = modelMapper.selectActive();
        if (m != null) {
            m.setApiKey(null);
        }
        return m;
    }

    private static String abbreviate(String s) {
        s = s.strip();
        return s.length() > 120 ? s.substring(0, 120) + "…" : s;
    }
}
