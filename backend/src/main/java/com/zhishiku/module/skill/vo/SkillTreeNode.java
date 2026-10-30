package com.zhishiku.module.skill.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 知识库左侧「赛道 → 博主」树 */
@Data
public class SkillTreeNode {
    private String scope;
    /** track / creator */
    private String type;
    private Long id;
    private String label;
    private String avatar;
    private String color;
    private Integer skillCount;
    /** 博主节点所属赛道，未分类为 null */
    private Long trackId;
    private List<SkillTreeNode> children = new ArrayList<>();
}
