package com.zhishiku.module.task.executor;

/**
 * 任务处理器：新增任务类型时实现此接口并注册为 Spring Bean 即可
 */
public interface TaskHandler {

    /** 对应 {@link com.zhishiku.common.constant.TaskType} */
    String type();

    /**
     * 执行任务。抛出异常即视为失败，异常消息会展示给用户
     */
    void handle(TaskContext ctx) throws Exception;
}
