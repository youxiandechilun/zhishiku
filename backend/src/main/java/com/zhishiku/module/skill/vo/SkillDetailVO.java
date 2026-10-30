package com.zhishiku.module.skill.vo;

import com.zhishiku.module.video.entity.Video;
import lombok.Data;

import java.util.List;

@Data
public class SkillDetailVO {
    private SkillVO skill;
    /** 来源视频 */
    private List<Video> videos;
    private List<SkillSourceVO> sourceSkills;
}
