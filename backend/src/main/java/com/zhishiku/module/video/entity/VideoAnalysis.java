package com.zhishiku.module.video.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 单视频分析报告 */
@Data
public class VideoAnalysis {
    private Long id;
    private Long videoId;
    private String content;
    private String summary;
    private String topic;
    /** JSON 数组 */
    private String tags;
    private Double hookScore;
    private Boolean usedAudio;
    private String audioStatus;
    private String transcript;
    private String audioModelName;
    private Integer frameCount;
    private String modelName;
    private Integer inputTokens;
    private Integer outputTokens;
    private LocalDateTime createTime;
}
