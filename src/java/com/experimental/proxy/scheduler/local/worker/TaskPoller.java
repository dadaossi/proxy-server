package com.experimental.proxy.scheduler.local.worker;

import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.config.TaskProperties;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.entity.TaskStateEntity;
import com.experimental.proxy.core.persistence.repository.TaskDataRepository;
import com.experimental.proxy.scheduler.core.AsyncTaskResult;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.core.executor.CommonTaskExecutor;
import com.experimental.proxy.scheduler.local.LocalSchedulerTaskJob;
import com.experimental.proxy.scheduler.local.queue.TaskQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

/**
 * 任务轮询器
 * 从队列中获取任务并直接使用CommonTaskExecutor处理
 */
@Component
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
public class TaskPoller {
    private static final Logger log = LoggerFactory.getLogger(TaskPoller.class);

    private final TaskQueue queue;
    private final TaskDataRepository taskDataRepository;
    private final TaskStateService taskStateService;
    private final TaskProperties taskProperties;
    private final LocalSchedulerTaskJob localTaskJob;
    private final CommonTaskExecutor commonTaskExecutor;
    private final HttpExecutorFactory executorFactory;
    private final ThreadPoolTaskExecutor callbackExecutor;
    
    @Autowired
    private ApplicationContext applicationContext;

    public TaskPoller(TaskQueue queue, 
                     TaskDataRepository taskDataRepository,
                     TaskStateService taskStateService, 
                     TaskProperties taskProperties,
                     LocalSchedulerTaskJob localTaskJob,
                     CommonTaskExecutor commonTaskExecutor,
                     HttpExecutorFactory executorFactory,
                     @Qualifier("callbackExecutorPool") ThreadPoolTaskExecutor callbackExecutor) {
        this.queue = queue;
        this.taskDataRepository = taskDataRepository;
        this.taskStateService = taskStateService;
        this.taskProperties = taskProperties;
        this.localTaskJob = localTaskJob;
        this.commonTaskExecutor = commonTaskExecutor;
        this.executorFactory = executorFactory;
        this.callbackExecutor = callbackExecutor;
    }

    @Scheduled(fixedDelay = 100)
    public void pollAndDispatch() {
        while(true) {
            String taskId = queue.tryDequeue();
            if (taskId == null) return;
            try {
                // 根据配置智能选择执行方式
                // 通过ApplicationContext获取代理对象，确保@Async生效
                TaskPoller proxy = applicationContext.getBean(TaskPoller.class);
                if (executorFactory.isAsyncSupported()) {
                    log.debug("Using async execution for task: {} with executor: {}", taskId, executorFactory.getExecutorType());
                    proxy.executeTaskAsync(taskId);
                } else {
                    log.debug("Using sync execution for task: {} with executor: {}", taskId, executorFactory.getExecutorType());
                    proxy.executeTask(taskId);
                }
            } catch (RejectedExecutionException rex) {
                // 线程池饱和，优先本地重入队，避免频繁更新数据库
                log.warn("executor saturated, requeue task {} locally", taskId);
                boolean requeued = queue.enqueue(taskId);
                if (requeued) {
                    // 避免忙循环：短暂 sleep 再结束本轮
                    try {
                        long backoffMs = taskProperties.getDelay().getExecutorSaturatedBackoffMs();
                        if (backoffMs > 0) Thread.sleep(backoffMs);
                    } catch (InterruptedException ignored) { }
                    return;
                }
                // 若本地队列也满了，才回退为 WAITING_RETRY，避免丢失
                try {
                    long backoff = taskProperties.getDelay().getQueueFullBackoffSeconds();
                    log.debug("local queue full, defer task {} by {}s", taskId, backoff);
                    taskStateService.markWaitingRetry(taskId, backoff, "executor saturated & queue full", null);
                } catch (Exception ignore) {
                    log.error("failed to defer task {} after rejection", taskId);
                }
                return;
            } catch (RuntimeException ex) {
                log.error("unexpected error when submitting task {}: {}", taskId, ex.toString());
            }
        }
    }
    
    /**
     * 异步执行任务
     */
    @Async("taskWorkerPool")
    public void executeTaskAsync(String taskId) {
        try {
            // 标记任务为运行中
            TaskStateEntity taskState = taskStateService.markRunning(taskId, 30); // 默认30秒租期
            log.debug("Exec task async: {}", taskId);
            if (taskState == null) {
                log.warn("Failed to mark task as running: {}", taskId);
                return;
            }
            
            // 获取任务数据
            TaskDataEntity taskData = taskDataRepository.findByTaskId(taskId).orElse(null);
            if (taskData == null) {
                log.error("Task data not found: {}", taskId);
                taskStateService.markFailed(taskId, "Task data not found");
                return;
            }
            
            // 构建调度器上下文
            Map<String, Object> schedulerContext = new HashMap<>();
            schedulerContext.put("taskState", taskState);
            
            // 使用通用执行器异步执行任务
            AsyncTaskResult asyncResult = commonTaskExecutor.executeTaskAsync(taskData, localTaskJob, taskStateService, schedulerContext);
            
                    // 添加完成回调（在回调线程池中执行，避免阻塞IO线程）
                    asyncResult.onComplete(result -> {
                        log.debug("Async task completed: {} -> {}", taskId, result.isSuccess() ? "SUCCESS" : "FAILURE");
                    });
            
        } catch (Exception e) {
            log.error("Error executing async task: {}", taskId, e);
        }
    }
    
    /**
     * 同步执行任务
     */
    @Async("taskWorkerPool")
    public void executeTask(String taskId) {
        try {
            // 标记任务为运行中
            TaskStateEntity taskState = taskStateService.markRunning(taskId, 30); // 默认30秒租期
            log.debug("Exec task sync: {}", taskId);
            if (taskState == null) {
                log.warn("Failed to mark task as running: {}", taskId);
                return;
            }
            
            // 获取任务数据
            TaskDataEntity taskData = taskDataRepository.findByTaskId(taskId).orElse(null);
            if (taskData == null) {
                log.error("Task data not found: {}", taskId);
                taskStateService.markFailed(taskId, "Task data not found");
                return;
            }
            
            // 构建调度器上下文
            Map<String, Object> schedulerContext = new HashMap<>();
            schedulerContext.put("taskState", taskState);
            
            // 使用通用执行器同步执行任务
            commonTaskExecutor.executeTask(taskData, localTaskJob, taskStateService, schedulerContext);
            
        } catch (Exception e) {
            log.error("Error executing sync task: {}", taskId, e);
        }
    }
}
