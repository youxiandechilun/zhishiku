package com.zhishiku.module.track.vo;

import com.zhishiku.module.track.entity.Track;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TrackVO extends Track {
    private Integer creatorCount;
    private Integer skillCount;
}
