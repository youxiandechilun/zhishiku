package com.zhishiku.module.llm.mapper;

import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface LlmModelMapper {

    List<LlmModel> selectByProviderId(@Param("providerId") Long providerId, @Param("keyword") String keyword);

    LlmModel selectById(Long id);

    ActiveModelVO selectActive();
    ActiveModelVO selectActiveAudio();

    ActiveModelVO selectWithProvider(Long id);

    /** 严格插入；重复模型由服务层单独处理，不忽略长度和其他数据错误。 */
    int insert(LlmModel model);

    int update(LlmModel model);

    int clearActive();

    int setActive(Long id);
    int clearActiveAudio();
    int setActiveAudio(Long id);

    int deleteByIds(@Param("ids") List<Long> ids);

    int deleteByProviderIds(@Param("providerIds") List<Long> providerIds);
}
