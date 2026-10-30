package com.zhishiku.module.task.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台任务 */
@Data
public class Task {
    private Long id;
    private String type;
    private String title;
    private String status;
    private Integer progress;
    private String stage;
    private Long creatorId;
    private Long videoId;
    private String payload;
    private String result;
    private String error;
    private String logs;
    private Integer inputTokens;
    private Integer outputTokens;
    private LocalDateTime createTime;
    private LocalDateTime startTime;
    private LocalDateTime finishTime;
}
