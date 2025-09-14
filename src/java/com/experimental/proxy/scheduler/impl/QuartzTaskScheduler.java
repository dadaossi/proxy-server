package com.experimental.proxy.scheduler.impl;

import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.limit.AdvancedRateLimiter;
import com.experimental.proxy.config.TaskProperties;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskScheduler;
import com.experimental.proxy.scheduler.handler.TaskHandler;
import com.experimental.proxy.scheduler.quartz.QuartzTaskJob;
import com.experimental.proxy.util.IdGenerator;
import org.quartz.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 基于Quartz的任务调度器实现
 * 完全使用Quartz的任务持久化和调度机制，不依赖taskState表
 */
@Component("quartzTaskScheduler")
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "quartz")
public class QuartzTaskScheduler implements TaskScheduler {
    private static final Logger log = LoggerFactory.getLogger(QuartzTaskScheduler.class);
    
    private final TaskProperties taskProperties;
    private final HttpExecutor httpExecutor;
    private final AdvancedRateLimiter rateLimiter;
    private final List<TaskHandler> handlers;
    private final Scheduler scheduler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    
    private static final String HTTP_TASK_GROUP = "http-tasks";

    public QuartzTaskScheduler(TaskProperties taskProperties,
                              HttpExecutor httpExecutor,
                              AdvancedRateLimiter rateLimiter,
                              List<TaskHandler> handlers,
                              Scheduler scheduler) {
        this.taskProperties = taskProperties;
        this.httpExecutor = httpExecutor;
        this.rateLimiter = rateLimiter;
        this.handlers = handlers;
        this.scheduler = scheduler;
    }

    @Override
    public void start() {
        try {
            // 将依赖注入到调度器上下文中
            scheduler.getContext().put("taskProperties", taskProperties);
            scheduler.getContext().put("httpExecutor", httpExecutor);
            scheduler.getContext().put("rateLimiter", rateLimiter);
            scheduler.getContext().put("handlers", handlers);
            
            // 启动调度器
            if (!scheduler.isStarted()) {
                scheduler.start();
            }
            
            running.set(true);
            log.info("QuartzTaskScheduler started - ready to accept tasks");
        } catch (SchedulerException e) {
            log.error("Failed to start QuartzTaskScheduler", e);
            throw new RuntimeException("Failed to start QuartzTaskScheduler", e);
        }
    }

    @Override
    public void stop() {
        try {
            // 停止调度器
            if (scheduler.isStarted()) {
                scheduler.shutdown();
            }
            
            running.set(false);
            log.info("QuartzTaskScheduler stopped");
        } catch (SchedulerException e) {
            log.error("Failed to stop QuartzTaskScheduler", e);
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public String getType() {
        return "quartz";
    }

    @Override
    public boolean createAndSubmitTask(TaskDataEntity taskData, Integer maxRetryCount) {
        if (!running.get()) {
            log.warn("Scheduler not running, cannot submit task: {}", taskData.getTaskId());
            return false;
        }
        
        String taskId = taskData.getTaskId();
        
        try {
            // 创建Quartz Job
            JobDetail jobDetail = JobBuilder.newJob(QuartzTaskJob.class)
                    .withIdentity(taskId, HTTP_TASK_GROUP)
                    .usingJobData(QuartzTaskJob.KEY_TASK_ID, taskId)
                    .usingJobData(QuartzTaskJob.KEY_REQUEST_DATA, taskData.getRequestData())
                    .usingJobData(QuartzTaskJob.KEY_CALLBACK_URL, taskData.getCallbackUrl() != null ? taskData.getCallbackUrl() : "")
                    .usingJobData(QuartzTaskJob.KEY_MAX_RETRY, maxRetryCount != null ? maxRetryCount : 5)
                    .usingJobData(QuartzTaskJob.KEY_ATTEMPT_COUNT, 1)
                    .usingJobData(QuartzTaskJob.KEY_TENANT_ID, taskData.getTenantId() != null ? taskData.getTenantId() : "default")
                    .build();
            
            // 创建立即执行的Trigger
            Trigger trigger = TriggerBuilder.newTrigger()
                    .withIdentity("trigger_" + taskId, HTTP_TASK_GROUP)
                    .startNow()
                    .build();
            
            // 调度任务
            scheduler.scheduleJob(jobDetail, trigger);
            
            log.debug("Task submitted to Quartz scheduler: {}", taskId);
            return true;
            
        } catch (SchedulerException e) {
            log.error("Failed to submit task to Quartz scheduler: {}", taskId, e);
            return false;
        }
    }
    
    @Override
    public boolean cancelTask(String taskId) {
        if (!running.get()) {
            log.warn("Scheduler not running, cannot cancel task: {}", taskId);
            return false;
        }
        
        try {
            // 删除Quartz Job和Trigger
            JobKey jobKey = JobKey.jobKey(taskId, HTTP_TASK_GROUP);
            TriggerKey triggerKey = TriggerKey.triggerKey("trigger_" + taskId, HTTP_TASK_GROUP);
            
            // 先取消调度Trigger
            boolean triggerUnscheduled = scheduler.unscheduleJob(triggerKey);
            if (triggerUnscheduled) {
                log.debug("Trigger unscheduled for task: {}", taskId);
            }
            
            // 再删除Job
            boolean jobDeleted = scheduler.deleteJob(jobKey);
            if (jobDeleted) {
                log.info("Task cancelled successfully in Quartz scheduler: {}", taskId);
                return true;
            } else {
                log.warn("Task not found in Quartz scheduler: {}", taskId);
                return false;
            }
            
        } catch (SchedulerException e) {
            log.error("Failed to cancel task in Quartz scheduler: {}", taskId, e);
            return false;
        }
    }

}
