package com.zhishiku.module.setting.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 分析参数。字段名即 sys_setting 表里的键
 */
@Data
public class SettingsDTO {
    @Min(value = 1, message = "同时分析数至少为 1")
    @Max(value = 10, message = "同时分析数最多为 10")
    private Integer analyzeConcurrency = 2;

    @Min(value = 4, message = "每个视频至少抽 4 帧")
    @Max(value = 100, message = "每个视频最多抽 100 帧")
    private Integer maxFrames = 24;

    @Min(value = 320, message = "画面宽度不能小于 320")
    @Max(value = 1920, message = "画面宽度不能大于 1920")
    private Integer frameWidth = 720;

    /** 是否把音轨一起发给模型（模型需支持音频） */
    private Boolean sendAudio = true;

    @Min(value = 30, message = "最长视频不能小于 30 秒")
    private Integer maxVideoSeconds = 900;

    @Min(value = 500, message = "请求间隔不能小于 500 毫秒")
    private Integer fetchIntervalMs = 1500;

    @Min(value = 1, message = "默认拉取数量至少 1 条")
    @Max(value = 1000, message = "默认拉取数量最多 1000 条")
    private Integer defaultFetchCount = 30;
    @Min(0) @Max(1000)
    private Integer defaultPopularCount = 30;
}
