package com.zhishiku.module.creator.vo;

import com.zhishiku.module.creator.entity.Creator;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CreatorVO extends Creator {
    private String trackName;
    private String trackColor;
    private Integer videoCount;
    private Integer analyzedCount;
    private Integer skillCount;
}
