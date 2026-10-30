package com.zhishiku.module.track.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TrackDTO {
    private Long id;
    @NotBlank(message = "请填写赛道名称")
    @Size(max = 64, message = "赛道名称最多 64 个字")
    private String name;
    @Size(max = 500, message = "说明最多 500 个字")
    private String description;
    @Size(max = 16, message = "颜色值最多 16 个字符")
    private String color;
    private Integer sort;
}
