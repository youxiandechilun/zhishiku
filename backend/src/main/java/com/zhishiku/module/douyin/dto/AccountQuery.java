package com.zhishiku.module.douyin.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AccountQuery extends PageQuery {
    private String name;
    private String status;
    private Boolean enabled;
}
