package com.experimental.proxy.core.service;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.entity.TaskStateEntity;
import com.experimental.proxy.core.persistence.repository.TaskDataRepository;
import com.experimental.proxy.core.persistence.repository.TaskStateRepository;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.util.InstanceId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 本地任务状态服务实现
 * 提供任务状态变更的原子操作
 */
@Service("localTaskStateService")
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
public class LocalTaskStateService implements TaskStateService {
    private final TaskStateRepository taskStateRepository;
    private final TaskDataRepository taskDataRepository;
    private final InstanceId instanceId;

    public LocalTaskStateService(TaskStateRepository taskStateRepository, 
                                TaskDataRepository taskDataRepository, 
                                InstanceId instanceId) {
        this.taskStateRepository = taskStateRepository;
        this.taskDataRepository = taskDataRepository;
        this.instanceId = instanceId;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public TaskStateEntity markRunning(String taskId, long leaseSeconds) {
        Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
        if (opt.isEmpty()) return null;
        TaskStateEntity t = opt.get();
        if (!"SCHEDULING".equals(t.getStatus())) return null;
        if (t.getLeaseExpiresAt() == null || !t.getLeaseExpiresAt().isAfter(OffsetDateTime.now())) return null;
        if (t.getLeaseOwner() == null || !t.getLeaseOwner().equals(instanceId.get())) return null;
        t.setStatus("RUNNING");
        t.setLeaseExpiresAt(OffsetDateTime.now().plusSeconds(leaseSeconds));
        t.setUpdatedAt(OffsetDateTime.now());
        return t;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markWaitingRetry(String taskId, long delaySeconds, String lastError, Integer nextAttempt) {
        Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
        if (opt.isEmpty()) return;
        TaskStateEntity t = opt.get();
        t.setStatus("WAITING_RETRY");
        t.setNextRunAt(OffsetDateTime.now().plusSeconds(delaySeconds));
        if (nextAttempt != null) t.setAttemptCount(nextAttempt);
        t.setLeaseExpiresAt(null);
        t.setUpdatedAt(OffsetDateTime.now());
        // 错误信息记录在数据表
        taskDataRepository.findByTaskId(taskId).ifPresent(d -> { 
            d.setLastError(lastError); 
            d.setUpdatedAt(OffsetDateTime.now()); 
        });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSucceeded(String taskId, String responseData) {
        Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
        if (opt.isEmpty()) return;
        TaskStateEntity t = opt.get();
        t.setStatus("SUCCEEDED");
        t.setFinishedAt(OffsetDateTime.now());
        t.setUpdatedAt(OffsetDateTime.now());
        taskDataRepository.findByTaskId(taskId).ifPresent(d -> { 
            d.setResponseData(responseData); 
            d.setUpdatedAt(OffsetDateTime.now()); 
        });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(String taskId, String lastError) {
        Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
        if (opt.isEmpty()) return;
        TaskStateEntity t = opt.get();
        t.setStatus("FAILED");
        t.setFinishedAt(OffsetDateTime.now());
        t.setUpdatedAt(OffsetDateTime.now());
        taskDataRepository.findByTaskId(taskId).ifPresent(d -> { 
            d.setLastError(lastError); 
            d.setUpdatedAt(OffsetDateTime.now()); 
        });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void attachCallbackTaskId(String parentTaskId, String callbackTaskId) {
        taskDataRepository.findByTaskId(parentTaskId).ifPresent(p -> { 
            if (p.getCallbackTaskId()==null) { 
                p.setCallbackTaskId(callbackTaskId); 
                p.setUpdatedAt(OffsetDateTime.now()); 
            } 
        });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markScheduling(String taskId, long schedulingTtlMs) {
        Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
        if (opt.isEmpty()) return;
        TaskStateEntity t = opt.get();
        if ("SUCCEEDED".equals(t.getStatus()) || "FAILED".equals(t.getStatus()) || "CANCELLED".equals(t.getStatus())) return;
        t.setLeaseOwner(instanceId.get());
        t.setLeaseExpiresAt(OffsetDateTime.now().plusSeconds(Math.max(1, schedulingTtlMs / 1000)));
        t.setStatus("SCHEDULING");
        t.setUpdatedAt(OffsetDateTime.now());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseExpiredLease(String taskId) {
        Optional<TaskStateEntity> opt = taskStateRepository.lockByTaskId(taskId);
        if (opt.isEmpty()) return;
        TaskStateEntity t = opt.get();
        var now = OffsetDateTime.now();
        t.setLeaseOwner(null);
        t.setLeaseExpiresAt(null);
        if ("SCHEDULING".equals(t.getStatus()) || "RUNNING".equals(t.getStatus()) || "LEASED".equals(t.getStatus())) {
            t.setStatus("WAITING_RETRY");
            t.setNextRunAt(now);
            t.setExpireAt(null);
        }
        t.setUpdatedAt(now);
    }
}
