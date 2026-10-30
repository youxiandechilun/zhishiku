package com.zhishiku.module.creator.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.creator.dto.CreatorAddDTO;
import com.zhishiku.module.creator.dto.CreatorEditDTO;
import com.zhishiku.module.creator.dto.CreatorQuery;
import com.zhishiku.module.creator.vo.CreatorVO;

import java.util.List;

public interface CreatorService {

    PageResult<CreatorVO> page(CreatorQuery query);

    CreatorVO detail(Long id);

    /** 解析主页链接并创建「拉取视频」任务，返回博主 ID */
    Long add(CreatorAddDTO dto);

    void update(CreatorEditDTO dto);

    /** 删除博主及其视频、分析报告、技能、创作记录 */
    void delete(List<Long> ids);

    /** 重新拉取资料与视频列表 */
    void refresh(List<Long> ids, Integer fetchCount, Integer popularCount);
}
