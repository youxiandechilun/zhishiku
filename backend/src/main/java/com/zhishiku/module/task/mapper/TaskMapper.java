package com.zhishiku.module.task.mapper;

import com.zhishiku.module.task.dto.TaskQuery;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.vo.TaskVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface TaskMapper {

    List<TaskVO> selectPage(TaskQuery query);

    long count(TaskQuery query);

    TaskVO selectVOById(Long id);

    Task selectById(Long id);
    Task lockById(Long id);

    List<Task> selectByIds(@Param("ids") List<Long> ids);

    /** 按创建顺序取待执行任务 */
    List<Task> selectPending(@Param("limit") int limit);

    /** 各状态数量，用于顶部统计 */
    List<Map<String, Object>> countByStatus();

    int insert(Task task);

    /** pending → running，返回 1 表示抢占成功 */
    int markRunning(Long id);

    int updateProgress(@Param("id") Long id, @Param("progress") Integer progress, @Param("stage") String stage);

    int appendLog(@Param("id") Long id, @Param("line") String line);

    int addTokens(@Param("id") Long id, @Param("input") int input, @Param("output") int output);
    int updatePayload(@Param("id") Long id, @Param("payload") String payload);
    int defer(Long id);
    Task selectActiveForVideo(Long videoId);
    Task selectActiveFetch(Long creatorId);

    int finish(@Param("id") Long id, @Param("status") String status, @Param("error") String error,
               @Param("result") String result);

    /** 重试：恢复为待执行并清空进度 */
    int resetToPending(@Param("ids") List<Long> ids);

    int cancel(@Param("ids") List<Long> ids);

    /** 服务启动时，把上次中断的运行中任务放回队列 */
    int requeueRunning();

    int deleteByIds(@Param("ids") List<Long> ids);

    int deleteByCreatorIds(@Param("creatorIds") List<Long> creatorIds);
}
