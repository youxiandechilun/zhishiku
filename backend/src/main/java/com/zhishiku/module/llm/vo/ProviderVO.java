package com.zhishiku.module.llm.vo;

import com.zhishiku.module.llm.entity.LlmProvider;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProviderVO extends LlmProvider {
    private Integer modelCount;
    /** 本供应商下被全局启用的模型名称 */
    private String activeModelName;
    private String activeAudioModelName;
}
