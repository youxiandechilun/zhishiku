package com.zhishiku.module.skill.mapper;

import com.zhishiku.module.skill.dto.SkillQuery;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.vo.SkillTreeNode;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.skill.vo.SkillSourceVO;
import com.zhishiku.module.video.entity.Video;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SkillMapper {

    List<SkillVO> selectVaultSkills();
    List<com.zhishiku.module.knowledge.vo.KnowledgeSource> selectVaultSources();

    List<SkillVO> selectPage(SkillQuery query);

    long count(SkillQuery query);

    SkillVO selectVOById(Long id);

    Skill selectById(Long id);
    Skill selectBySourceTaskId(Long taskId);
    List<Long> selectIdsByTrack(Long trackId);
    List<SkillSourceVO> selectSourceSkills(Long skillId);
    int insertSkillSource(@Param("skillId") Long skillId, @Param("source") SkillVO source);
    int deleteSourcesBySkillIds(@Param("skillIds") List<Long> skillIds);
    int clearTrack(@Param("trackIds") List<Long> trackIds);

    /** 博主维度的技能数（树的叶子），按赛道排序 */
    List<SkillTreeNode> selectCreatorNodes();
    List<SkillTreeNode> selectUnownedNodes();

    List<Skill> selectByVideoId(Long videoId);

    int insert(Skill skill);

    int update(Skill skill);

    int insertSkillVideos(@Param("skillId") Long skillId, @Param("videoIds") List<Long> videoIds);

    List<Video> selectVideosBySkillId(Long skillId);

    int deleteByIds(@Param("ids") List<Long> ids);

    int deleteSkillVideosBySkillIds(@Param("skillIds") List<Long> skillIds);

    int deleteSkillVideosByVideoIds(@Param("videoIds") List<Long> videoIds);

    List<Long> selectIdsByCreatorIds(@Param("creatorIds") List<Long> creatorIds);
}
