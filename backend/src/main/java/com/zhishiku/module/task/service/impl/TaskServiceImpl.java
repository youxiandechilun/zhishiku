package com.zhishiku.module.task.service.impl;

import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.task.dto.TaskQuery;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.TaskDispatcher;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.task.vo.TaskVO;
import com.zhishiku.module.video.mapper.VideoMapper;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    private final TaskMapper taskMapper;
    private final VideoMapper videoMapper;
    private final CreatorMapper creatorMapper;
    @Lazy
    private final TaskDispatcher dispatcher;

    @Override
    public Long submit(String type, String title, Long creatorId, Long videoId, Object payload) {
        Task t = new Task();
        t.setType(type);
        t.setTitle(title);
        t.setCreatorId(creatorId);
        t.setVideoId(videoId);
        t.setPayload(payload == null ? "{}" : JsonUtils.toJson(payload));
        taskMapper.insert(t);
        return t.getId();
    }

    @Override
    public PageResult<TaskVO> page(TaskQuery query) {
        return PageResult.of(() -> taskMapper.count(query), () -> taskMapper.selectPage(query));
    }

    @Override
    public TaskVO detail(Long id) {
        return BizException.notNull(taskMapper.selectVOById(id), "任务不存在");
    }

    @Override
    public Map<String, Long> stats() {
        Map<String, Long> m = new LinkedHashMap<>();
        for (String s : List.of(Status.PENDING, Status.RUNNING, Status.SUCCESS, Status.FAILED, Status.CANCELED)) {
            m.put(s, 0L);
        }
        for (Map<String, Object> row : taskMapper.countByStatus()) {
            m.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return m;
    }

    @Override
    public void retry(List<Long> ids) {
        List<Task> tasks = taskMapper.selectByIds(ids);
        List<Long> retryIds = tasks.stream()
                .filter(t -> Status.FAILED.equals(t.getStatus()) || Status.CANCELED.equals(t.getStatus()))
                .map(Task::getId).toList();
        BizException.isTrue(!retryIds.isEmpty(), "只有失败或已取消的任务可以重试");
        for (Task t : tasks) {
            if (!retryIds.contains(t.getId()) || !TaskType.COMPOSE_SKILL.equals(t.getType())) continue;
            var state = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parse(t.getPayload());
            state.remove(List.of("analysisDependencies", "analysisPrepared", "ownedTaskIds"));
            if (!state.has("resolvedVideoIds")) state.remove("fetchTaskId");
            taskMapper.updatePayload(t.getId(),JsonUtils.toJson(state));
        }
        taskMapper.resetToPending(retryIds);
        List<Long> videoIds = tasks.stream()
                .filter(t -> retryIds.contains(t.getId()) && TaskType.ANALYZE_VIDEO.equals(t.getType()))
                .map(Task::getVideoId).toList();
        if (!videoIds.isEmpty()) {
            videoMapper.updateAnalysisStatus(videoIds, Status.QUEUED);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(List<Long> ids) {
        java.util.Set<Long> cancelIds = new java.util.LinkedHashSet<>(ids);
        for (Long id : ids.stream().sorted().toList()) {
            Task parent = taskMapper.lockById(id);
            if (parent == null || !TaskType.COMPOSE_SKILL.equals(parent.getType())
                    || !List.of(Status.PENDING,Status.RUNNING).contains(parent.getStatus())) continue;
            JsonUtils.parse(parent.getPayload()).path("ownedTaskIds").forEach(n -> cancelIds.add(n.asLong()));
        }
        List<Long> all = List.copyOf(cancelIds);
        BizException.isTrue(taskMapper.cancel(all) > 0, "只有排队中或运行中的任务可以取消");
        dispatcher.interrupt(all);
        videoMapper.resetStaleAnalysisStatus();
        creatorMapper.resetStaleFetchStatus();
    }

    @Override
    public void delete(List<Long> ids) {
        BizException.isTrue(taskMapper.deleteByIds(ids) > 0, "排队中或运行中的任务不能删除，请先取消");
    }
}
