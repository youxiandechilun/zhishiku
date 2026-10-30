package com.zhishiku.module.creator.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreatorEditDTO {
    @NotNull(message = "缺少博主")
    private Long id;
    @NotNull(message = "请选择赛道")
    private Long trackId;
    @jakarta.validation.constraints.Size(max = com.zhishiku.common.util.TextLimits.CONTENT_CHARS, message = "备注内容过长")
    private String remark;
}
