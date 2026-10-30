package com.zhishiku.module.creation.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.creation.dto.CreateDTO;
import com.zhishiku.module.creation.dto.CreationQuery;
import com.zhishiku.module.creation.vo.CreationVO;

import java.util.List;

public interface CreationService {

    /** 用技能生成文案与拍摄方案（同步调用模型） */
    CreationVO create(CreateDTO dto);

    PageResult<CreationVO> page(CreationQuery query);

    CreationVO detail(Long id);

    void delete(List<Long> ids);
}
