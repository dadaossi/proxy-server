package com.experimental.proxy.core.service;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.entity.TaskStateEntity;
import com.experimental.proxy.core.persistence.repository.TaskDataRepository;
import com.experimental.proxy.core.persistence.repository.TaskStateRepository;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.util.InstanceId;
import org.quartz.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Quartz任务状态服务实现
 * 基于Quartz调度器的状态管理，同时维护TaskState表用于REST API查询
 */
@Service("quartzTaskStateService")
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "quartz")
public class QuartzTaskStateService implements TaskStateService {
    private static final Logger log = LoggerFactory.getLogger(QuartzTaskStateService.class);
    
    private final TaskStateRepository taskStateRepository;
    private final TaskDataRepository taskDataRepository;
    private final InstanceId instanceId;
    private final Scheduler scheduler;
    
    private static final String HTTP_TASK_GROUP = "http-tasks";

    public QuartzTaskStateService(TaskStateRepository taskStateRepository, 
                                TaskDataRepository taskDataRepository, 
                                InstanceId instanceId,
                                Scheduler scheduler) {
        this.taskStateRepository = taskStateRepository;
        this.taskDataRepository = taskDataRepository;
        this.instanceId = instanceId;
        this.scheduler = scheduler;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public TaskStateEntity markRunning(String taskId, long leaseSeconds) {
        // 对于Quartz调度器，检查Quartz Job是否存在且正在运行
        try {
            JobKey jobKey = JobKey.jobKey(taskId, HTTP_TASK_GROUP);
            if (!scheduler.checkExists(jobKey)) {
                log.warn("Quartz job not found: {}", taskId);
                return null;
            }
            
            // 更新TaskState表状态
            Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
            if (opt.isEmpty()) {
                log.warn("TaskState not found: {}", taskId);
                return null;
            }
            
            TaskStateEntity t = opt.get();
            t.setStatus("RUNNING");
            t.setLeaseExpiresAt(OffsetDateTime.now().plusSeconds(leaseSeconds));
            t.setLeaseOwner(instanceId.get());
            t.setUpdatedAt(OffsetDateTime.now());
            return taskStateRepository.save(t);
            
        } catch (SchedulerException e) {
            log.error("Failed to check Quartz job status: {}", taskId, e);
            return null;
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markWaitingRetry(String taskId, long delaySeconds, String lastError, Integer nextAttempt) {
        try {
            Optional<TaskStateEntity> opt = taskStateRepository.findByTaskId(taskId);
            if (opt.isEmpty()) {
                log.warn("TaskState not found for retry: {}", taskId);
                return;
            }
            
            TaskStateEntity t = opt.get();
            t.setStatus("WAITING_RETRY");
            t.setNextRunAt(OffsetDateTime.now().plusSeconds(delaySeconds));
            // lastError存储在TaskDataEntity中，不在TaskStateEntity中
            t.setAttemptCount(nextAttempt);
            t.setUpdatedAt(OffsetDateTime.now());
            taskStateRepository.save(t);
            
            log.debug("Task {} marked as waiting retry in {} seconds (attempt {})", taskId, delaySeconds, nextAttempt);
            
        } catch (Exception e) {
            log.error("Failed to mark task as waiting retry: {}", taskId, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSucceeded(String taskId, String responseData) {
        try {
            // 更新TaskData表的响应数据
            taskDataRepository.findByTaskId(taskId).ifPresent(taskData -> {
                taskData.setResponseData(responseData);
                taskData.setUpdatedAt(OffsetDateTime.now());
                taskDataRepository.save(taskData);
            });
            
            // 更新TaskState表状态
            Optional<TaskStateEntity> opt = taskStateRepository.findByTaskId(taskId);
            if (opt.isEmpty()) {
                log.warn("TaskState not found for success: {}", taskId);
                return;
            }
            
            TaskStateEntity t = opt.get();
            t.setStatus("SUCCEEDED");
            t.setFinishedAt(OffsetDateTime.now());
            t.setUpdatedAt(OffsetDateTime.now());
            taskStateRepository.save(t);
            
            log.debug("Task {} marked as succeeded", taskId);
            
        } catch (Exception e) {
            log.error("Failed to mark task as succeeded: {}", taskId, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(String taskId, String lastError) {
        try {
            // 更新TaskData表的错误信息
            taskDataRepository.findByTaskId(taskId).ifPresent(taskData -> {
                taskData.setLastError(lastError);
                taskData.setUpdatedAt(OffsetDateTime.now());
                taskDataRepository.save(taskData);
            });
            
            // 更新TaskState表状态
            Optional<TaskStateEntity> opt = taskStateRepository.findByTaskId(taskId);
            if (opt.isEmpty()) {
                log.warn("TaskState not found for failure: {}", taskId);
                return;
            }
            
            TaskStateEntity t = opt.get();
            t.setStatus("FAILED");
            // lastError存储在TaskDataEntity中，不在TaskStateEntity中
            t.setFinishedAt(OffsetDateTime.now());
            t.setUpdatedAt(OffsetDateTime.now());
            taskStateRepository.save(t);
            
            log.debug("Task {} marked as failed: {}", taskId, lastError);
            
        } catch (Exception e) {
            log.error("Failed to mark task as failed: {}", taskId, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void attachCallbackTaskId(String parentTaskId, String callbackTaskId) {
        try {
            taskDataRepository.findByTaskId(parentTaskId).ifPresent(parentTask -> {
                parentTask.setCallbackTaskId(callbackTaskId);
                parentTask.setUpdatedAt(OffsetDateTime.now());
                taskDataRepository.save(parentTask);
            });
            
            log.debug("Callback task {} attached to parent task {}", callbackTaskId, parentTaskId);
            
        } catch (Exception e) {
            log.error("Failed to attach callback task: {} to parent: {}", callbackTaskId, parentTaskId, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markScheduling(String taskId, long schedulingTtlMs) {
        try {
            Optional<TaskStateEntity> opt = taskStateRepository.findByTaskId(taskId);
            if (opt.isEmpty()) {
                log.warn("TaskState not found for scheduling: {}", taskId);
                return;
            }
            
            TaskStateEntity t = opt.get();
            t.setStatus("SCHEDULING");
            t.setLeaseExpiresAt(OffsetDateTime.now().plusNanos(schedulingTtlMs * 1_000_000L));
            t.setLeaseOwner(instanceId.get());
            t.setUpdatedAt(OffsetDateTime.now());
            taskStateRepository.save(t);
            
            log.debug("Task {} marked as scheduling", taskId);
            
        } catch (Exception e) {
            log.error("Failed to mark task as scheduling: {}", taskId, e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseExpiredLease(String taskId) {
        try {
            Optional<TaskStateEntity> opt = taskStateRepository.findByTaskId(taskId);
            if (opt.isEmpty()) {
                return;
            }
            
            TaskStateEntity t = opt.get();
            if ("SCHEDULING".equals(t.getStatus()) && 
                t.getLeaseExpiresAt() != null && 
                t.getLeaseExpiresAt().isBefore(OffsetDateTime.now())) {
                
                t.setStatus("PENDING");
                t.setLeaseExpiresAt(null);
                t.setLeaseOwner(null);
                t.setUpdatedAt(OffsetDateTime.now());
                taskStateRepository.save(t);
                
                log.debug("Released expired lease for task: {}", taskId);
            }
            
        } catch (Exception e) {
            log.error("Failed to release expired lease for task: {}", taskId, e);
        }
    }
}
