package com.zhishiku.module.skill.vo;

import com.zhishiku.module.skill.entity.Skill;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SkillVO extends Skill {
    private String creatorNickname;
    private String creatorAvatar;
    private String trackName;
    private String trackColor;
    private Integer videoCount;
    private Integer sourceSkillCount;
}
