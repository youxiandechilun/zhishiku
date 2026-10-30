package com.zhishiku.module.video.dto;

import com.zhishiku.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 视频查询，日期范围作用于发布时间 */
@Data
@EqualsAndHashCode(callSuper = true)
public class VideoQuery extends PageQuery {
    private Long trackId;
    private Long creatorId;
    private String keyword;
    private String analysisStatus;
    /** 排序：publish（默认，按发布时间）/ digg（按点赞） */
    private String orderBy;
}
