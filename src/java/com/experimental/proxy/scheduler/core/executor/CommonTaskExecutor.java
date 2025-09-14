package com.experimental.proxy.scheduler.core.executor;

import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.core.limit.AdvancedRateLimiter;
import com.experimental.proxy.config.TaskProperties;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.AsyncTaskResult;
import com.experimental.proxy.scheduler.core.TaskExecutionContext;
import com.experimental.proxy.scheduler.core.TaskJob;
import com.experimental.proxy.scheduler.core.TaskResult;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.handler.HttpTaskHandler;
import com.experimental.proxy.scheduler.handler.TaskHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 通用任务执行器
 * 负责执行任务并处理状态转换，与具体调度器解耦
 * 根据配置智能选择同步和异步两种执行方式
 * 异步回调使用专门的线程池，避免阻塞IO线程
 */
@Component
public class CommonTaskExecutor {
    private static final Logger log = LoggerFactory.getLogger(CommonTaskExecutor.class);
    
    private final HttpExecutorFactory executorFactory;
    private final AdvancedRateLimiter rateLimiter;
    private final TaskProperties taskProperties;
    private final List<TaskHandler> handlers;
    private final ThreadPoolTaskExecutor callbackExecutor;
    
    public CommonTaskExecutor(HttpExecutorFactory executorFactory,
                             AdvancedRateLimiter rateLimiter,
                             TaskProperties taskProperties,
                             List<TaskHandler> handlers,
                             @Qualifier("callbackExecutorPool") ThreadPoolTaskExecutor callbackExecutor) {
        this.executorFactory = executorFactory;
        this.rateLimiter = rateLimiter;
        this.taskProperties = taskProperties;
        this.handlers = handlers;
        this.callbackExecutor = callbackExecutor;
    }
    
    /**
     * 同步执行任务
     * @param taskData 任务数据
     * @param taskJob 任务Job实现
     * @param taskStateService 任务状态服务（可选，用于LocalTaskScheduler）
     * @param schedulerContext 调度器特定上下文
     * @return 是否成功开始执行
     */
    public boolean executeTask(TaskDataEntity taskData, 
                              TaskJob taskJob, 
                              TaskStateService taskStateService,
                              Map<String, Object> schedulerContext) {
        try {
            String taskId = taskData.getTaskId();
            log.debug("Executing task synchronously: {}", taskId);
            
            // 获取当前重试次数
            int currentAttempt = getCurrentAttemptCount(schedulerContext);
            
            // 构建执行上下文
            TaskExecutionContext context = buildTaskExecutionContext(taskStateService, schedulerContext);
            
            // 使用TaskJob执行任务
            TaskResult result = taskJob.execute(taskData, context);
            
            // 根据结果处理后续操作
            handleTaskResult(taskJob, taskData, result, context, currentAttempt);
            
            return true;
            
        } catch (Exception e) {
            log.error("Error executing task: {}", taskData.getTaskId(), e);
            try {
                int currentAttempt = getCurrentAttemptCount(schedulerContext);
                TaskExecutionContext context = buildTaskExecutionContext(taskStateService, schedulerContext);
                taskJob.onFailure(taskData, e.getMessage(), context);
            } catch (Exception ex) {
                log.error("Error handling task failure: {}", taskData.getTaskId(), ex);
            }
            return false;
        }
    }
    
    /**
     * 异步执行任务
     * @param taskData 任务数据
     * @param taskJob 任务Job实现
     * @param taskStateService 任务状态服务（可选，用于LocalTaskScheduler）
     * @param schedulerContext 调度器特定上下文
     * @return 异步任务结果
     */
    public AsyncTaskResult executeTaskAsync(TaskDataEntity taskData, 
                                           TaskJob taskJob, 
                                           TaskStateService taskStateService,
                                           Map<String, Object> schedulerContext) {
        String taskId = taskData.getTaskId();
        log.debug("Executing task asynchronously: {}", taskId);
        
        // 检查是否支持异步执行
        TaskHandler handler = selectHandler(taskData);
        if (handler instanceof HttpTaskHandler) {
            HttpTaskHandler httpHandler = (HttpTaskHandler) handler;
            if (httpHandler.isAsyncSupported()) {
                log.debug("Using async execution for HTTP task: {} with executor: {}", taskId, httpHandler.getExecutorType());
                // 使用异步HTTP执行器
                CompletableFuture<TaskResult> future = httpHandler.executeAsync(taskData)
                        .thenApplyAsync(result -> {
                            // 在回调线程池中处理异步结果，避免阻塞IO线程
                            handleAsyncTaskResult(taskJob, taskData, result, taskStateService, schedulerContext);
                            return result;
                        }, callbackExecutor)
                        .exceptionallyAsync(ex -> {
                            log.error("Async task execution failed: {}", taskId, ex);
                            // 在回调线程池中处理异步异常，避免阻塞IO线程
                            handleAsyncTaskFailure(taskJob, taskData, ex.getMessage(), taskStateService, schedulerContext);
                            return TaskResult.failure(ex.getMessage());
                        }, callbackExecutor);
                
                return new AsyncTaskResult(taskId, future, callbackExecutor);
            } else {
                log.debug("Async not supported for HTTP task: {} with executor: {}", taskId, httpHandler.getExecutorType());
            }
        }
        
        // 回退到同步执行（当前已在taskWorkerPool线程中，可以直接阻塞）
        log.debug("Falling back to sync execution for task: {}", taskId);
        try {
            int currentAttempt = getCurrentAttemptCount(schedulerContext);
            TaskExecutionContext context = buildTaskExecutionContext(taskStateService, schedulerContext);
            TaskResult result = taskJob.execute(taskData, context);
            handleTaskResult(taskJob, taskData, result, context, currentAttempt);
            
            // 创建已完成的CompletableFuture
            CompletableFuture<TaskResult> future = CompletableFuture.completedFuture(result);
            return new AsyncTaskResult(taskId, future, callbackExecutor);
            
        } catch (Exception e) {
            log.error("Error in sync fallback execution: {}", taskId, e);
            try {
                int currentAttempt = getCurrentAttemptCount(schedulerContext);
                TaskExecutionContext context = buildTaskExecutionContext(taskStateService, schedulerContext);
                taskJob.onFailure(taskData, e.getMessage(), context);
            } catch (Exception ex) {
                log.error("Error handling sync fallback failure: {}", taskId, ex);
            }
            
            // 创建已失败的CompletableFuture
            CompletableFuture<TaskResult> future = CompletableFuture.completedFuture(TaskResult.failure(e.getMessage()));
            return new AsyncTaskResult(taskId, future, callbackExecutor);
        }
    }
    
    /**
     * 处理任务执行结果
     */
    private void handleTaskResult(TaskJob taskJob, TaskDataEntity taskData, TaskResult result, TaskExecutionContext context, int currentAttempt) {
        if (result.isSuccess()) {
            taskJob.onSuccess(taskData, result, context);
        } else if (result.isLimited()) {
            // 限流情况，延迟重试
            int nextAttempt = currentAttempt + 1;
            taskJob.onRetry(taskData, result.getErrorMessage(), nextAttempt, context);
        } else {
            // 失败情况，检查是否需要重试
            int maxRetry = getMaxRetryCountFromTaskData(taskData);
            int nextAttempt = currentAttempt + 1;
            if (nextAttempt <= maxRetry) {
                taskJob.onRetry(taskData, result.getErrorMessage(), nextAttempt, context);
            } else {
                taskJob.onFailure(taskData, result.getErrorMessage(), context);
            }
        }
    }
    
    /**
     * 处理异步任务执行结果
     */
    private void handleAsyncTaskResult(TaskJob taskJob, TaskDataEntity taskData, TaskResult result, 
                                     TaskStateService taskStateService, Map<String, Object> schedulerContext) {
        try {
            int currentAttempt = getCurrentAttemptCount(schedulerContext);
            TaskExecutionContext context = buildTaskExecutionContext(taskStateService, schedulerContext);
            handleTaskResult(taskJob, taskData, result, context, currentAttempt);
        } catch (Exception e) {
            log.error("Error handling async task result: {}", taskData.getTaskId(), e);
        }
    }
    
    /**
     * 处理异步任务执行失败
     */
    private void handleAsyncTaskFailure(TaskJob taskJob, TaskDataEntity taskData, String error, 
                                      TaskStateService taskStateService, Map<String, Object> schedulerContext) {
        try {
            TaskExecutionContext context = buildTaskExecutionContext(taskStateService, schedulerContext);
            taskJob.onFailure(taskData, error, context);
        } catch (Exception e) {
            log.error("Error handling async task failure: {}", taskData.getTaskId(), e);
        }
    }
    
    /**
     * 选择任务处理器
     */
    private TaskHandler selectHandler(TaskDataEntity taskData) {
        for (TaskHandler handler : handlers) {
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
    
    /**
     * 从任务数据中获取最大重试次数
     */
    private int getMaxRetryCountFromTaskData(TaskDataEntity taskData) {
        try {
            // 从TaskDataEntity的requestData中解析重试配置
            if (taskData.getRequestData() != null) {
                var requestData = com.experimental.proxy.util.JsonUtil.fromJson(taskData.getRequestData(), com.experimental.proxy.api.dto.SubmitTaskRequest.class);
                if (requestData != null && requestData.getRetryBackoff() != null && requestData.getRetryBackoff().getMaxRetryCount() != null) {
                    return requestData.getRetryBackoff().getMaxRetryCount();
                }
            }
        } catch (Exception e) {
            log.debug("Could not get max retry count from task data, using default: {}", e.getMessage());
        }
        
        // 如果无法从任务数据中获取，使用默认配置
        return taskProperties.getRetry().getMaxRetryCount();
    }
    
    /**
     * 获取当前重试次数
     */
    private int getCurrentAttemptCount(Map<String, Object> schedulerContext) {
        if (schedulerContext == null) {
            return 0; // 首次执行
        }
        
        // 从调度器上下文获取重试次数
        Object attemptCountObj = schedulerContext.get("attemptCount");
        if (attemptCountObj instanceof Integer) {
            return (Integer) attemptCountObj;
        }
        
        // 从TaskState获取重试次数（LocalTaskScheduler）
        Object taskStateObj = schedulerContext.get("taskState");
        if (taskStateObj != null) {
            try {
                // 使用反射获取attemptCount，避免强依赖TaskStateEntity
                java.lang.reflect.Method getAttemptCountMethod = taskStateObj.getClass().getMethod("getAttemptCount");
                Object attemptCount = getAttemptCountMethod.invoke(taskStateObj);
                if (attemptCount instanceof Integer) {
                    return (Integer) attemptCount;
                }
            } catch (Exception e) {
                log.debug("Could not get attempt count from task state: {}", e.getMessage());
            }
        }
        
        return 0; // 默认首次执行
    }
    
    /**
     * 构建任务执行上下文
     */
    private TaskExecutionContext buildTaskExecutionContext(TaskStateService taskStateService, Map<String, Object> schedulerContext) {
        Map<String, Object> contextMap = new HashMap<>();
        contextMap.put("httpExecutor", executorFactory.getHttpExecutor());
        contextMap.put("rateLimiter", rateLimiter);
        contextMap.put("taskProperties", taskProperties);
        contextMap.put("handlers", handlers);
        if (schedulerContext != null) {
            contextMap.putAll(schedulerContext); // 包含调度器特定的上下文
        }
        
        return new TaskExecutionContext(executorFactory.getHttpExecutor(), rateLimiter, taskProperties, handlers, taskStateService, contextMap);
    }
}
