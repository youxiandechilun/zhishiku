package com.zhishiku.module.llm.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.llm.dto.ProviderDTO;
import com.zhishiku.module.llm.dto.ProviderQuery;
import com.zhishiku.module.llm.vo.ProviderVO;

import java.util.List;

public interface LlmProviderService {

    PageResult<ProviderVO> page(ProviderQuery query);

    /** 新增后自动拉取一次模型列表，返回新增的模型数 */
    int add(ProviderDTO dto);

    void update(ProviderDTO dto);

    void delete(List<Long> ids);

    /** 从供应商拉取模型列表，返回新增数量 */
    int syncModels(Long providerId);
}
