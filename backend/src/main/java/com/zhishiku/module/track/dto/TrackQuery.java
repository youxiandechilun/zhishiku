package com.zhishiku.module.track.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TrackQuery extends PageQuery {
    /** 赛道名称（模糊） */
    private String name;
}
