package com.zhishiku.module.task.executor;

/** 依赖任务尚未结束，释放工作线程，稍后由调度器继续。 */
public class TaskDeferredException extends RuntimeException {
    public TaskDeferredException() { super(null, null, false, false); }
}
