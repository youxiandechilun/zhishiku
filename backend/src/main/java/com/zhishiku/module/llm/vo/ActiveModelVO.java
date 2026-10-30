package com.zhishiku.module.llm.vo;

import com.zhishiku.module.llm.entity.LlmModel;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 全局启用的模型（带上供应商连接信息，仅后端内部使用） */
@Data
@EqualsAndHashCode(callSuper = true)
public class ActiveModelVO extends LlmModel {
    private String providerName;
    private String protocol;
    private String baseUrl;
    private String apiKey;

    public String label() {
        String name = getDisplayName() == null || getDisplayName().isBlank() ? getModelId() : getDisplayName();
        return providerName + " / " + name;
    }
}
