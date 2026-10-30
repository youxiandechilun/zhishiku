package com.zhishiku.module.task.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.task.dto.TaskQuery;
import com.zhishiku.module.task.vo.TaskVO;

import java.util.List;
import java.util.Map;

public interface TaskService {

    /**
     * 提交后台任务
     *
     * @return 任务 ID
     */
    Long submit(String type, String title, Long creatorId, Long videoId, Object payload);

    PageResult<TaskVO> page(TaskQuery query);

    TaskVO detail(Long id);

    /** 各状态数量 */
    Map<String, Long> stats();

    void retry(List<Long> ids);

    void cancel(List<Long> ids);

    void delete(List<Long> ids);
}
