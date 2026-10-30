package com.zhishiku.module.creation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 用技能创作文案与拍摄方案 */
@Data
public class CreateDTO {
    @NotNull(message = "请选择技能")
    private Long skillId;
    @NotBlank(message = "请填写选题")
    @Size(max = 500, message = "选题最多 500 个字")
    private String topic;
    @Size(max = 2000, message = "补充要求最多 2000 个字")
    private String requirement;
    /** 期望时长（秒） */
    private Integer duration;
}
