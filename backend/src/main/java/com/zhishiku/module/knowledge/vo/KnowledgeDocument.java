package com.zhishiku.module.knowledge.vo;

import java.util.List;

/** Stable document identity is independent of its display name and filesystem path. */
public record KnowledgeDocument(String key, String path, String title, String kind, String description,
                                List<String> tags, Long skillId, Long videoId, Long creatorId, Long trackId,
                                String scope, String updatedAt, boolean editable, boolean movable, List<String> aliases) {
    public KnowledgeDocument {
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
    }

    public KnowledgeDocument(String key, String path, String title, String kind, String description,
                             List<String> tags, Long skillId, Long videoId, Long creatorId, Long trackId,
                             String scope, String updatedAt, boolean editable, boolean movable) {
        this(key, path, title, kind, description, tags, skillId, videoId, creatorId, trackId, scope, updatedAt, editable, movable, List.of());
    }
}
