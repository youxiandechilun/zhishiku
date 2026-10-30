package com.zhishiku.module.skill.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 技能（知识库条目） */
@Data
public class Skill {
    private Long id;
    private Long creatorId;
    private Long trackId;
    /** focused / creator / track / fusion */
    private String scope = "focused";
    private String directions = "[]";
    private String sourceSnapshot;
    private Long sourceTaskId;
    private String name;
    private String description;
    /** JSON 数组 */
    private String tags;
    private String content;
    private String modelName;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
