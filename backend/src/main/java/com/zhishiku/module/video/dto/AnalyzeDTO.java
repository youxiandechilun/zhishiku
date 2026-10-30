package com.zhishiku.module.video.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

/**
 * 提交视频分析
 * scope：selected = 只分析 videoIds；unanalyzed = 博主所有未分析 / 失败的视频；all = 博主全部视频（重新分析）
 */
@Data
public class AnalyzeDTO {
    @NotBlank(message = "请选择分析范围")
    @Pattern(regexp = "selected|unanalyzed|all", message = "分析范围不正确")
    private String scope;
    private Long creatorId;
    private List<Long> videoIds;
}
