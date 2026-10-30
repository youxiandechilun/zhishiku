package com.zhishiku.module.knowledge.vo;

import java.util.List;

public record KnowledgeSnapshot(List<KnowledgeDocument> documents, List<KnowledgeEdge> edges,
                                String syncedAt, String revision, List<KnowledgeFolder> folders) {
}
