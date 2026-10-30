package com.zhishiku.module.video.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 视频 */
@Data
public class Video {
    private Long id;
    private String awemeId;
    private Long creatorId;
    private String title;
    /** 列表 / 文档的简短标题；title 继续保存完整原始文案并交给模型。 */
    public String getDisplayTitle() { return com.zhishiku.common.util.TitleUtils.displayTitle(title); }
    private String cover;
    private Double duration;
    private Boolean imagePost;
    private Long diggCount;
    private Long commentCount;
    private Long collectCount;
    private Long shareCount;
    private LocalDateTime publishTime;
    /** JSON 数组：视频作品为候选播放地址，图文作品为图片地址 */
    private String mediaUrls;
    /** JSON：配乐标题、作者、时长与候选播放地址。 */
    private String musicInfo;
    private String localPath;
    /** none/queued/running/done/failed */
    private String analysisStatus;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
