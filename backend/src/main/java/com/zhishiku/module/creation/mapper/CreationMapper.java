package com.zhishiku.module.creation.mapper;

import com.zhishiku.module.creation.dto.CreationQuery;
import com.zhishiku.module.creation.entity.Creation;
import com.zhishiku.module.creation.vo.CreationVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CreationMapper {

    List<CreationVO> selectPage(CreationQuery query);

    long count(CreationQuery query);

    CreationVO selectVOById(Long id);

    int insert(Creation creation);

    int deleteByIds(@Param("ids") List<Long> ids);

    int deleteBySkillIds(@Param("skillIds") List<Long> skillIds);
}
