package com.zhishiku.module.creator.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 通过主页链接添加博主 */
@Data
public class CreatorAddDTO {
    @NotBlank(message = "请粘贴博主主页链接或分享口令")
    private String url;
    @NotNull(message = "请选择赛道")
    private Long trackId;
    @Min(value = 1, message = "拉取数量至少 1 条")
    @Max(value = 1000, message = "拉取数量最多 1000 条")
    private Integer fetchCount;
    @Min(0) @Max(1000)
    private Integer popularCount;
    @jakarta.validation.constraints.Size(max = com.zhishiku.common.util.TextLimits.CONTENT_CHARS, message = "备注内容过长")
    private String remark;
}
