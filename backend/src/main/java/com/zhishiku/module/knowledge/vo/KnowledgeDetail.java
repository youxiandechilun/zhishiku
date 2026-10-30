package com.zhishiku.module.knowledge.vo;

public record KnowledgeDetail(KnowledgeDocument document, String markdown, String content, String editableContent, String version) {
}
