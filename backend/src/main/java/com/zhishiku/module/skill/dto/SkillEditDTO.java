package com.zhishiku.module.skill.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class SkillEditDTO {
    @NotNull(message = "缺少技能")
    private Long id;
    @NotBlank(message = "请填写技能名称")
    @Size(max = 128, message = "名称最多 128 个字")
    private String name;
    @Size(max = com.zhishiku.common.util.TextLimits.CONTENT_CHARS, message = "简介内容过长")
    private String description;
    @Size(max = 100, message = "标签最多 100 个")
    private List<@Size(max = 4096, message = "单个标签内容过长") String> tags;
    @NotBlank(message = "技能正文不能为空")
    private String content;
}
