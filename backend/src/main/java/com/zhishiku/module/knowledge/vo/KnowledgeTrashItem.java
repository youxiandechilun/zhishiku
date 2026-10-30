package com.zhishiku.module.knowledge.vo;

import java.time.LocalDateTime;

public record KnowledgeTrashItem(String key, String path, String title, String kind, LocalDateTime trashedAt) { }
