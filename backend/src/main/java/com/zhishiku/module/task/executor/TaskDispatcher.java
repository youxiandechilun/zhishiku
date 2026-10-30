package com.zhishiku.module.task.executor;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 任务调度：每秒从数据库取待执行任务，按类型限制并发后交给线程池
 */
@Slf4j
@Component
public class TaskDispatcher implements ApplicationRunner {

    private final Map<String, TaskHandler> handlers;
    private final ThreadPoolTaskExecutor executor;
    private final TaskMapper taskMapper;
    private final VideoMapper videoMapper;
    private final CreatorMapper creatorMapper;
    private final SettingService settingService;
    private final AppProperties props;
    private final com.zhishiku.module.knowledge.service.KnowledgeVaultService knowledgeVault;

    private final Map<Long, Future<?>> running = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> runningByType = new ConcurrentHashMap<>();
    private volatile boolean ready = false;

    public TaskDispatcher(List<TaskHandler> handlers,
                          @Qualifier("taskRunner") ThreadPoolTaskExecutor executor,
                          TaskMapper taskMapper, VideoMapper videoMapper, CreatorMapper creatorMapper,
                          SettingService settingService, AppProperties props,
                          com.zhishiku.module.knowledge.service.KnowledgeVaultService knowledgeVault) {
        this.handlers = handlers.stream().collect(Collectors.toMap(TaskHandler::type, Function.identity()));
        this.executor = executor;
        this.taskMapper = taskMapper;
        this.videoMapper = videoMapper;
        this.creatorMapper = creatorMapper;
        this.settingService = settingService;
        this.props = props;
        this.knowledgeVault = knowledgeVault;
    }

    @Override
    public void run(ApplicationArguments args) {
        int n = taskMapper.requeueRunning();
        videoMapper.resetStaleAnalysisStatus();
        creatorMapper.resetStaleFetchStatus();
        if (n > 0) {
            log.info("恢复上次中断的任务 {} 个", n);
        }
        ready = true;
    }

    @Scheduled(fixedDelay = 1000, initialDelay = 2000)
    public void dispatch() {
        if (!ready) {
            return;
        }
        List<Task> pending = taskMapper.selectPending(100);
        for (Task task : pending) {
            AtomicInteger counter = runningByType.computeIfAbsent(task.getType(), k -> new AtomicInteger());
            if (counter.get() >= limitOf(task.getType())) {
                continue;
            }
            if (taskMapper.markRunning(task.getId()) != 1) {
                continue;
            }
            counter.incrementAndGet();
            try {
                running.put(task.getId(), executor.submit(() -> execute(task, counter)));
            } catch (java.util.concurrent.RejectedExecutionException e) {
                counter.decrementAndGet();
                taskMapper.defer(task.getId());
                break;
            }
        }
    }

    /** 中断正在运行的任务线程（数据库状态由调用方改为已取消） */
    public void interrupt(List<Long> ids) {
        for (Long id : ids) {
            Future<?> f = running.get(id);
            if (f != null) {
                f.cancel(true);
            }
        }
    }

    private void execute(Task task, AtomicInteger counter) {
        TaskContext ctx = new TaskContext(task, taskMapper);
        try {
            TaskHandler handler = handlers.get(task.getType());
            if (handler == null) {
                throw new IllegalStateException("未知的任务类型：" + task.getType());
            }
            handler.handle(ctx);
            Object result = ctx.getResult();
            taskMapper.finish(task.getId(), Status.SUCCESS, null, result == null ? null : JsonUtils.toJson(result));
        } catch (TaskDeferredException e) {
            taskMapper.defer(task.getId());
        } catch (TaskCanceledException e) {
            Thread.interrupted();
            ctx.log("任务已取消");
        } catch (Throwable e) {
            // 清掉中断标志，保证后面能正常写库，线程也能被线程池复用
            if (Thread.interrupted()) {
                ctx.log("任务已取消");
            } else {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                log.warn("任务 {} 失败：{}", task.getId(), msg, e);
                ctx.log("失败：" + msg);
                taskMapper.finish(task.getId(), Status.FAILED, msg, null);
            }
        } finally {
            knowledgeVault.requestSync();
            counter.decrementAndGet();
            running.remove(task.getId());
        }
    }

    private int limitOf(String type) {
        return switch (type) {
            case TaskType.ANALYZE_VIDEO -> settingService.get().getAnalyzeConcurrency();
            case TaskType.FETCH_CREATOR -> props.getTask().getFetchConcurrency();
            default -> props.getTask().getDistillConcurrency();
        };
    }
}
