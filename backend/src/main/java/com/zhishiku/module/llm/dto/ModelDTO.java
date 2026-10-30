package com.zhishiku.module.llm.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 模型能力配置 */
@Data
public class ModelDTO {
    @NotNull(message = "缺少模型")
    private Long id;
    @jakarta.validation.constraints.Size(max = 4096, message = "模型显示名称过长")
    private String displayName;
    private Boolean supportsVision;
    private Boolean supportsAudio;
    @Min(value = 4000, message = "上下文长度不能小于 4000")
    private Integer contextLength;
    @Min(value = 1000, message = "最大输出不能小于 1000")
    private Integer maxOutputTokens;
    @Min(value = 1, message = "图片数至少为 1")
    @Max(value = 200, message = "图片数最多 200")
    private Integer maxImages;
    @DecimalMin(value = "0", message = "温度不能小于 0")
    @DecimalMax(value = "2", message = "温度不能大于 2")
    private Double temperature;
}
