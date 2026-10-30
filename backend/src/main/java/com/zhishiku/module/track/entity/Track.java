package com.zhishiku.module.track.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 赛道 */
@Data
public class Track {
    private Long id;
    private String name;
    private String description;
    private String color;
    private Integer sort;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
