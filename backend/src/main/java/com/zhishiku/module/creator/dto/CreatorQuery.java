package com.zhishiku.module.creator.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CreatorQuery extends PageQuery {
    /** 昵称 / 抖音号 */
    private String keyword;
    /** 传 -1 表示查「未分类」 */
    private Long trackId;
    private String fetchStatus;
}
