package com.zhishiku.module.creation.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 创作记录 */
@Data
public class Creation {
    private Long id;
    private Long skillId;
    private String topic;
    private String requirement;
    private String content;
    private LocalDateTime createTime;
}
