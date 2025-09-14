package com.experimental.proxy.scheduler.quartz;

import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.AsyncTaskResult;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.core.executor.CommonTaskExecutor;
import com.experimental.proxy.scheduler.quartz.QuartzSchedulerTaskJob;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Quartz任务执行Job
 * 负责从JobDataMap中提取任务数据，根据配置智能选择同步或异步执行方式
 */
@Component
public class QuartzTaskJob implements Job {
    private static final Logger log = LoggerFactory.getLogger(QuartzTaskJob.class);
    
    // JobDataMap keys
    public static final String KEY_TASK_ID = "taskId";
    public static final String KEY_REQUEST_DATA = "requestData";
    public static final String KEY_CALLBACK_URL = "callbackUrl";
    public static final String KEY_MAX_RETRY = "maxRetry";
    public static final String KEY_ATTEMPT_COUNT = "attemptCount";
    public static final String KEY_TENANT_ID = "tenantId";
    
    // Job group
    private static final String HTTP_TASK_GROUP = "http-tasks";
    
    private final CommonTaskExecutor commonTaskExecutor;
    private final QuartzSchedulerTaskJob quartzTaskJob;
    private final HttpExecutorFactory executorFactory;
    private final ThreadPoolTaskExecutor callbackExecutor;
    private final TaskStateService taskStateService;
    
    public QuartzTaskJob(CommonTaskExecutor commonTaskExecutor, 
                        QuartzSchedulerTaskJob quartzTaskJob,
                        HttpExecutorFactory executorFactory,
                        @Qualifier("callbackExecutorPool") ThreadPoolTaskExecutor callbackExecutor,
                        TaskStateService taskStateService) {
        this.commonTaskExecutor = commonTaskExecutor;
        this.quartzTaskJob = quartzTaskJob;
        this.executorFactory = executorFactory;
        this.callbackExecutor = callbackExecutor;
        this.taskStateService = taskStateService;
    }

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        JobDataMap dataMap = context.getJobDetail().getJobDataMap();

        String taskId = dataMap.getString(KEY_TASK_ID);
        String requestDataJson = dataMap.getString(KEY_REQUEST_DATA);
        String callbackUrl = dataMap.getString(KEY_CALLBACK_URL);
        Integer maxRetry = dataMap.getIntValue(KEY_MAX_RETRY);
        Integer attemptCount = dataMap.getIntValue(KEY_ATTEMPT_COUNT);
        String tenantId = dataMap.getString(KEY_TENANT_ID);

        log.debug("Executing Quartz task: {}, attempt: {}/{}", taskId, attemptCount, maxRetry);

        try {
            // 构建TaskDataEntity
            TaskDataEntity taskData = buildTaskDataEntity(taskId, requestDataJson, callbackUrl, tenantId);
            
            // 构建调度器上下文
            Map<String, Object> schedulerContext = buildSchedulerContext(context);
            schedulerContext.put("attemptCount", attemptCount); // 传递当前重试次数
            
            // 根据配置智能选择执行方式
            if (executorFactory.isAsyncSupported()) {
                log.debug("Using async execution for Quartz task: {} with executor: {}", taskId, executorFactory.getExecutorType());
                // 异步执行任务
                AsyncTaskResult asyncResult = commonTaskExecutor.executeTaskAsync(taskData, quartzTaskJob, taskStateService, schedulerContext);
                
                // 添加完成回调（在回调线程池中执行，避免阻塞IO线程）
                asyncResult.onComplete(result -> {
                    log.debug("Async Quartz task completed: {} -> {}", taskId, result.isSuccess() ? "SUCCESS" : "FAILURE");
                });
            } else {
                log.debug("Using sync execution for Quartz task: {} with executor: {}", taskId, executorFactory.getExecutorType());
                // 同步执行任务
                commonTaskExecutor.executeTask(taskData, quartzTaskJob, taskStateService, schedulerContext);
            }

        } catch (Exception e) {
            log.error("Task execution failed: {}", taskId, e);
            throw new JobExecutionException("Failed to execute task: " + taskId, e);
        }
    }

    private TaskDataEntity buildTaskDataEntity(String taskId, String requestDataJson, String callbackUrl, String tenantId) {
        TaskDataEntity taskData = new TaskDataEntity();
        taskData.setTaskId(taskId);
        taskData.setTenantId(tenantId);
        taskData.setCallbackUrl(callbackUrl);
        taskData.setRequestData(requestDataJson);
        taskData.setType("NORMAL");
        // 设置默认的重试配置
        taskData.setBackoffStrategy("exponential");
        taskData.setBackoffBaseMs(1000L);
        taskData.setBackoffMaxMs(30000L);
        taskData.setBackoffJitter(0.0);
        return taskData;
    }
    
    private Map<String, Object> buildSchedulerContext(JobExecutionContext context) {
        Map<String, Object> schedulerContext = new HashMap<>();
        schedulerContext.put("quartzScheduler", context.getScheduler());
        return schedulerContext;
    }

}
