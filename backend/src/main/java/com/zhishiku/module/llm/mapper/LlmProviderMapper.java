package com.zhishiku.module.llm.mapper;

import com.zhishiku.module.llm.dto.ProviderQuery;
import com.zhishiku.module.llm.entity.LlmProvider;
import com.zhishiku.module.llm.vo.ProviderVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface LlmProviderMapper {

    List<ProviderVO> selectPage(ProviderQuery query);

    long count(ProviderQuery query);

    LlmProvider selectById(Long id);

    int insert(LlmProvider provider);

    int update(LlmProvider provider);

    int deleteByIds(@Param("ids") List<Long> ids);
}
