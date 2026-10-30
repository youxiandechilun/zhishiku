package com.zhishiku.module.llm.service;

import com.zhishiku.module.llm.dto.ModelDTO;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.llm.vo.ModelTestVO;

import java.util.List;

public interface LlmModelService {

    List<LlmModel> listByProvider(Long providerId, String keyword);

    void update(ModelDTO dto);

    void delete(List<Long> ids);

    /** 设为全局启用（同一时间只有一个） */
    void activate(Long id);
    void activateAudio(Long id);
    void deactivateAudio();
    /** 内部使用，包含凭据；未配置时返回 null。 */
    ActiveModelVO getActiveAudio();
    ActiveModelVO getActiveAudioForDisplay();

    ModelTestVO test(Long id);

    /** 发一段测试音，成功则自动勾选「支持音频」，失败则取消勾选 */
    ModelTestVO testAudio(Long id);

    /** 当前启用的模型，没有则抛出业务异常 */
    ActiveModelVO requireActive();

    /** 当前启用的模型（前端展示用，已隐藏密钥），没有返回 null */
    ActiveModelVO getActiveForDisplay();
}
