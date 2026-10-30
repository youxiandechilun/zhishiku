package com.zhishiku.module.video.vo;

import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.video.entity.VideoAnalysis;
import lombok.Data;

import java.util.List;

@Data
public class VideoDetailVO {
    private VideoVO video;
    private VideoAnalysis analysis;
    /** 引用了该视频的技能 */
    private List<Skill> skills;
}
