package com.zhishiku.module.llm.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 模型供应商 */
@Data
public class LlmProvider {
    private Long id;
    private String name;
    /** chat / responses / anthropic */
    private String protocol;
    private String baseUrl;
    private String apiKey;
    private String remark;
    /** 指定模型 ID 的 JSON 数组；空表示获取全部模型。 */
    private String modelFilter;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
