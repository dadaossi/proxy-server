package com.experimental.proxy.scheduler.quartz;

import com.experimental.proxy.core.callback.CallbackTaskFactory;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskExecutionContext;
import com.experimental.proxy.scheduler.core.TaskJob;
import com.experimental.proxy.scheduler.core.TaskResult;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.handler.TaskHandler;
import com.experimental.proxy.util.BackoffCalculator;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Date;

/**
 * Quartz调度器的TaskJob实现
 * 负责调用TaskHandler执行任务，并处理Quartz特定的状态管理
 */
@Component
public class QuartzSchedulerTaskJob implements TaskJob {
    private static final Logger log = LoggerFactory.getLogger(QuartzSchedulerTaskJob.class);
    
    // Job group
    private static final String HTTP_TASK_GROUP = "http-tasks";
    
    private final CallbackTaskFactory callbackTaskFactory;
    
    public QuartzSchedulerTaskJob(CallbackTaskFactory callbackTaskFactory) {
        this.callbackTaskFactory = callbackTaskFactory;
    }
    
    @Override
    public TaskResult execute(TaskDataEntity taskData, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.debug("Executing QuartzSchedulerTaskJob for task: {}", taskId);
        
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
        log.info("Quartz task succeeded: {}", taskId);
        
        // 更新任务状态为成功（通过TaskStateService）
        TaskStateService taskStateService = context.getTaskStateService();
        if (taskStateService != null) {
            taskStateService.markSucceeded(taskId, result.getResponseData());
        } else {
            log.warn("TaskStateService is null, cannot update task status for: {}", taskId);
        }
        
        // 创建回调任务
        callbackTaskFactory.createIfNeeded(taskData);
    }
    
    @Override
    public void onFailure(TaskDataEntity taskData, String error, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.error("Quartz task failed: {}", taskId);
        
        // 更新任务状态为失败（通过TaskStateService）
        TaskStateService taskStateService = context.getTaskStateService();
        if (taskStateService != null) {
            taskStateService.markFailed(taskId, error);
        } else {
            log.warn("TaskStateService is null, cannot update task status for: {}", taskId);
        }
        
        // 创建回调任务
        callbackTaskFactory.createIfNeeded(taskData);
    }
    
    @Override
    public void onRetry(TaskDataEntity taskData, String error, int attemptCount, TaskExecutionContext context) {
        String taskId = taskData.getTaskId();
        log.info("Quartz task retry scheduled: {}, attempt: {}", taskId, attemptCount);
        
        // 计算重试延迟 - 参考LocalSchedulerTaskJob的实现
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
        
        // 使用Quartz调度重试任务
        scheduleQuartzRetry(taskData, attemptCount, waitSeconds, context);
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
    
    private void scheduleQuartzRetry(TaskDataEntity taskData, int attemptCount, long delaySeconds, TaskExecutionContext context) {
        try {
            String taskId = taskData.getTaskId();
            
            // 从context中获取Quartz Scheduler
            Scheduler scheduler = context.getSchedulerContext("quartzScheduler", Scheduler.class);
            if (scheduler == null) {
                log.error("Cannot get Quartz scheduler for retry task: {}", taskId);
                return;
            }
            
            // 从TaskDataEntity中获取重试配置，避免直接访问数据库
            int maxRetryCount = 5; // 默认值
            try {
                // 从TaskDataEntity的requestData中解析重试配置
                if (taskData.getRequestData() != null) {
                    var requestData = com.experimental.proxy.util.JsonUtil.fromJson(taskData.getRequestData(), com.experimental.proxy.api.dto.SubmitTaskRequest.class);
                    if (requestData != null && requestData.getRetryBackoff() != null && requestData.getRetryBackoff().getMaxRetryCount() != null) {
                        maxRetryCount = requestData.getRetryBackoff().getMaxRetryCount();
                    }
                }
            } catch (Exception e) {
                log.debug("Could not get max retry count from task data, using default: {}", e.getMessage());
            }
            
            // 创建重试任务的JobDetail
            JobDetail retryJobDetail = JobBuilder.newJob(QuartzTaskJob.class)
                    .withIdentity(taskId + "_retry_" + attemptCount, HTTP_TASK_GROUP)
                    .usingJobData(QuartzTaskJob.KEY_TASK_ID, taskId)
                    .usingJobData(QuartzTaskJob.KEY_REQUEST_DATA, taskData.getRequestData())
                    .usingJobData(QuartzTaskJob.KEY_CALLBACK_URL, taskData.getCallbackUrl() != null ? taskData.getCallbackUrl() : "")
                    .usingJobData(QuartzTaskJob.KEY_MAX_RETRY, maxRetryCount) // 使用从任务状态获取的重试次数
                    .usingJobData(QuartzTaskJob.KEY_ATTEMPT_COUNT, attemptCount)
                    .usingJobData(QuartzTaskJob.KEY_TENANT_ID, taskData.getTenantId() != null ? taskData.getTenantId() : "default")
                    .build();
            
            // 创建延迟触发的Trigger
            Trigger retryTrigger = TriggerBuilder.newTrigger()
                    .withIdentity("retry_trigger_" + taskId + "_" + attemptCount, HTTP_TASK_GROUP)
                    .startAt(Date.from(Instant.now().plusSeconds(delaySeconds)))
                    .build();
            
            // 调度重试任务
            scheduler.scheduleJob(retryJobDetail, retryTrigger);
            log.info("Successfully scheduled retry task {} in {} seconds (attempt {})", taskId, delaySeconds, attemptCount);
            
        } catch (Exception e) {
            log.error("Failed to schedule retry task: {}", taskData.getTaskId(), e);
        }
    }
    
}
