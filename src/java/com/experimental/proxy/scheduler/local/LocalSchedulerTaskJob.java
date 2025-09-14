package com.experimental.proxy.scheduler.local;

import com.experimental.proxy.core.callback.CallbackTaskFactory;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskExecutionContext;
import com.experimental.proxy.scheduler.core.TaskJob;
import com.experimental.proxy.scheduler.core.TaskResult;
import com.experimental.proxy.scheduler.handler.TaskHandler;
import com.experimental.proxy.util.BackoffCalculator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * LocalTaskScheduler的任务Job实现
 * 负责调用TaskHandler执行任务，并处理LocalTaskScheduler特定的状态管理
 */
@Component
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
public class LocalSchedulerTaskJob implements TaskJob {
    private static final Logger log = LoggerFactory.getLogger(LocalSchedulerTaskJob.class);
    
    private final CallbackTaskFactory callbackTaskFactory;
    
    public LocalSchedulerTaskJob(CallbackTaskFactory callbackTaskFactory) {
        this.callbackTaskFactory = callbackTaskFactory;
    }
    
    @Override
    public TaskResult execute(TaskDataEntity taskData, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.debug("Executing LocalSchedulerTaskJob for task: {}", taskId);
        
        try {
            // 选择适合的TaskHandler
            TaskHandler handler = selectHandler(taskData, context);
            if (handler == null) {
                log.warn("No handler found for task: {}", taskId);
                return TaskResult.failure("No suitable handler found");
            }
            
            // 执行任务
            return handler.execute(taskData);
            
        } catch (Exception e) {
            log.error("Task execution failed: {}", taskId, e);
            return TaskResult.failure(e.getMessage());
        }
    }
    
    @Override
    public void onSuccess(TaskDataEntity taskData, TaskResult result, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.info("LocalScheduler task succeeded: {}", taskId);
        
        // 更新任务状态为成功
        context.getTaskStateService().markSucceeded(taskId, result.getResponseData());
        
        // 创建回调任务
        callbackTaskFactory.createIfNeeded(taskData);
    }
    
    @Override
    public void onFailure(TaskDataEntity taskData, String error, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.error("Task failed: {}", taskId);
        
        // 更新任务状态为失败
        context.getTaskStateService().markFailed(taskId, error);
        
        // 创建回调任务
        callbackTaskFactory.createIfNeeded(taskData);
    }
    
    @Override
    public void onRetry(TaskDataEntity taskData, String error, int attemptCount, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.info("Scheduling retry for task: {}, attempt: {}", taskId, attemptCount);
        
        // 计算重试延迟
        long base = taskData.getBackoffBaseMs() != null ? taskData.getBackoffBaseMs() : 
                   context.getTaskProperties().getRetry().getBaseIntervalMs();
        long max = taskData.getBackoffMaxMs() != null ? taskData.getBackoffMaxMs() : 
                  context.getTaskProperties().getRetry().getMaxIntervalMs();
        double jitter = taskData.getBackoffJitter() != null ? taskData.getBackoffJitter() : 
                       context.getTaskProperties().getRetry().getJitterFactor();
        String strategy = taskData.getBackoffStrategy() != null ? taskData.getBackoffStrategy() : 
                         context.getTaskProperties().getRetry().getStrategy();
        
        long delayMs = BackoffCalculator.nextIntervalMs(strategy, attemptCount, base, max, jitter);
        long minRetrySec = context.getTaskProperties().getRetry().getMinRetrySeconds();
        long waitSeconds = Math.max(minRetrySec, delayMs / 1000);
        
        // 更新任务状态为等待重试
        context.getTaskStateService().markWaitingRetry(taskId, waitSeconds, error, attemptCount);
    }
    
    private TaskHandler selectHandler(TaskDataEntity taskData, TaskExecutionContext context) {
        for (TaskHandler handler : context.getHandlers()) {
            try {
                if (handler.supports(taskData)) {
                    return handler;
                }
            } catch (Exception e) {
                log.debug("Handler {} does not support task: {}", handler.getClass().getSimpleName(), taskData.getTaskId());
            }
        }
        return null;
    }
}
