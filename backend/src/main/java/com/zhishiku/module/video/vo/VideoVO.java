package com.zhishiku.module.video.vo;

import com.zhishiku.module.video.entity.Video;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class VideoVO extends Video {
    private String creatorNickname;
    private String summary;
    private String topic;
    private Double hookScore;
}
