package com.zhishiku.module.creation.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CreationQuery extends PageQuery {
    private String keyword;
    private Long skillId;
    private Long creatorId;
}
