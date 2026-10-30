package com.zhishiku.module.task.executor;

public class TaskCanceledException extends RuntimeException {

    public TaskCanceledException() {
        super("任务已取消");
    }
}
