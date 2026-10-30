package com.zhishiku.module.skill.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SkillQuery extends PageQuery {
    /** 名称 / 简介 / 标签 */
    private String keyword;
    private Long trackId;
    private Long creatorId;
    private String scope;
}
