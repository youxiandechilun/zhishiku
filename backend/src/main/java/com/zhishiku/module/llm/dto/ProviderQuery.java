package com.zhishiku.module.llm.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProviderQuery extends PageQuery {
    private String name;
    private String protocol;
}
