package com.zhishiku.module.douyin.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 抖音账号 */
@Data
public class DouyinAccount {
    private Long id;
    private String name;
    private String uid;
    private String avatar;
    private String stateFile;
    /** valid / invalid */
    private String status;
    private Boolean enabled;
    private Integer useCount;
    private LocalDateTime lastUsedTime;
    private String lastError;
    private LocalDateTime createTime;
}
