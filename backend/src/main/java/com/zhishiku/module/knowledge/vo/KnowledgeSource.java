package com.zhishiku.module.knowledge.vo;

import lombok.Data;

@Data
public class KnowledgeSource {
    private Long skillId;
    private Long sourceSkillId;
    private Long videoId;
    private String sourceName;
}
