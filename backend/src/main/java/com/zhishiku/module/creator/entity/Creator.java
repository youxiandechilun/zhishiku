package com.zhishiku.module.creator.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 博主 */
@Data
public class Creator {
    private Long id;
    private String secUserId;
    private String homepageUrl;
    private Long trackId;
    private String nickname;
    private String uniqueId;
    private String avatar;
    private String signature;
    private Long followerCount;
    private Long totalFavorited;
    private Integer awemeCount;
    private String ipLocation;
    private String remark;
    /** pending/fetching/done/failed */
    private String fetchStatus;
    private LocalDateTime lastFetchTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
