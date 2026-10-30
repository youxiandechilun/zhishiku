package com.zhishiku.module.task.executor;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.mapper.TaskMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 任务运行上下文：进度、日志、token 统计、取消检查
 */
@Slf4j
public class TaskContext {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Getter
    private final Task task;
    private final TaskMapper taskMapper;
    private Object result;

    public TaskContext(Task task, TaskMapper taskMapper) {
        this.task = task;
        this.taskMapper = taskMapper;
    }

    public JsonNode payload() {
        String p = task.getPayload();
        return p == null || p.isBlank() ? JsonUtils.newObject() : JsonUtils.parse(p);
    }

    public void progress(int progress, String stage) {
        checkCanceled();
        taskMapper.updateProgress(task.getId(), Math.max(0, Math.min(99, progress)), stage);
        log(stage);
    }

    public void log(String message) {
        log.info("[任务 {}] {}", task.getId(), message);
        taskMapper.appendLog(task.getId(), "[" + LocalTime.now().format(TIME) + "] " + message + "\n");
    }

    public void addTokens(int input, int output) {
        taskMapper.addTokens(task.getId(), input, output);
    }

    /** 用户点了取消或线程被中断时抛出 {@link TaskCanceledException} */
    public void checkCanceled() {
        if (Thread.currentThread().isInterrupted()) {
            throw new TaskCanceledException();
        }
        Task latest = taskMapper.selectById(task.getId());
        if (latest == null || Status.CANCELED.equals(latest.getStatus())) {
            throw new TaskCanceledException();
        }
    }

    public void setResult(Object result) {
        this.result = result;
    }

    public Object getResult() {
        return result;
    }
}
