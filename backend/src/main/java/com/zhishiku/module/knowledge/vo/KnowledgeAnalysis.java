package com.zhishiku.module.knowledge.vo;

import com.zhishiku.module.video.entity.VideoAnalysis;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class KnowledgeAnalysis extends VideoAnalysis {
    private String title;
    private String awemeId;
    private Boolean imagePost;
    private Long creatorId;
}
