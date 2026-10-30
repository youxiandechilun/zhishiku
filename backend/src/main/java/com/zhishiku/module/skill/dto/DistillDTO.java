package com.zhishiku.module.skill.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/** 提炼技能：videoIds 为空表示「按主题自动分组提炼全部已分析视频」 */
@Data
public class DistillDTO {
    @NotNull(message = "缺少博主")
    private Long creatorId;
    @jakarta.validation.constraints.Size(max = 10000, message = "单次提炼最多选择 10000 条作品")
    private List<Long> videoIds;
    /** 额外的提炼方向，例如「重点总结开头钩子」 */
    @jakarta.validation.constraints.Size(max = com.zhishiku.common.util.TextLimits.CONTENT_CHARS, message = "提炼方向内容过长")
    private String focus;
}
