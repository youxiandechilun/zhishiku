package com.zhishiku.module.skill.vo;
import lombok.Data;
@Data
public class SkillSourceVO {
    private Long id;
    private String name;
    private String scope;
    private String creatorNickname;
    private String trackName;
    private Boolean available;
}
