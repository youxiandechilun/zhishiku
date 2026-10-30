package com.zhishiku.module.knowledge.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class KnowledgeEntry {
    private String key;
    private String kind;
    private String path;
    private String title;
    private String description;
    private String tags;
    private String content;
    private LocalDateTime updateTime;
}
