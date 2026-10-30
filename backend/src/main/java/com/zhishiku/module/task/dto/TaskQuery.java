package com.zhishiku.module.task.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TaskQuery extends PageQuery {
    private String keyword;
    private String type;
    private String status;
    private Long creatorId;
}
