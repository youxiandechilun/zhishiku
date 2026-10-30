package com.zhishiku.module.llm.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 模型 */
@Data
public class LlmModel {
    private Long id;
    private Long providerId;
    private String modelId;
    private String displayName;
    private Boolean supportsVision;
    private Boolean supportsAudio;
    private Integer contextLength;
    private Integer maxOutputTokens;
    private Integer maxImages;
    private Double temperature;
    private Boolean active;
    /** 语音转写用途，与视频分析模型独立选择。 */
    private Boolean audioActive;
    private LocalDateTime createTime;
}
