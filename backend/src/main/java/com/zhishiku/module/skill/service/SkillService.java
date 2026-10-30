package com.zhishiku.module.skill.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.skill.dto.DistillDTO;
import com.zhishiku.module.skill.dto.SkillEditDTO;
import com.zhishiku.module.skill.dto.SkillQuery;
import com.zhishiku.module.skill.vo.SkillDetailVO;
import com.zhishiku.module.skill.vo.SkillTreeNode;
import com.zhishiku.module.skill.vo.SkillVO;

import java.util.List;

public interface SkillService {

    PageResult<SkillVO> page(SkillQuery query);

    /** 知识库左侧「赛道 → 博主」树 */
    List<SkillTreeNode> tree();

    SkillDetailVO detail(Long id);

    void update(SkillEditDTO dto);

    void delete(List<Long> ids);

    /** 导出为 SKILL.md 文本 */
    String exportMarkdown(Long id);

    /** 提交提炼任务，返回任务 ID */
    Long distill(DistillDTO dto);
}
