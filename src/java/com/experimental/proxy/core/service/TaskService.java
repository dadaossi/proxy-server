package com.experimental.proxy.core.service;

import com.experimental.proxy.api.dto.SubmitTaskRequest;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.entity.TaskStateEntity;
import com.experimental.proxy.core.persistence.repository.TaskDataRepository;
import com.experimental.proxy.core.persistence.repository.TaskStateRepository;
import com.experimental.proxy.scheduler.core.TaskScheduler;
import com.experimental.proxy.util.HashUtil;
import com.experimental.proxy.util.IdGenerator;
import com.experimental.proxy.util.JsonUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class TaskService {
    private final TaskDataRepository taskDataRepository;
    private final TaskStateRepository taskStateRepository;
    private final TaskScheduler taskScheduler;

    public TaskService(TaskDataRepository taskDataRepository, 
                      TaskStateRepository taskStateRepository,
                      TaskScheduler taskScheduler) {
        this.taskDataRepository = taskDataRepository;
        this.taskStateRepository = taskStateRepository;
        this.taskScheduler = taskScheduler;
    }

    @Transactional
    public String submit(SubmitTaskRequest req) {
        String tenantId = "default";
        if (req.getIdempotencyKey() != null) {
            var existing = taskDataRepository.findByIdempotencyKeyAndTenantId(req.getIdempotencyKey(), tenantId);
            if (existing.isPresent()) {
                return existing.get().getTaskId();
            }
        }

        String taskId = IdGenerator.newId("t");
        
        // 1. 先写入任务数据到taskData表
        TaskDataEntity data = new TaskDataEntity();
        data.setTaskId(taskId);
        data.setTenantId(tenantId);
        data.setIdempotencyKey(req.getIdempotencyKey());
        data.setType("NORMAL");
        if (req.getRetryBackoff()!=null) {
            var rb = req.getRetryBackoff();
            data.setBackoffStrategy(rb.getStrategy()==null?"exponential":rb.getStrategy());
            data.setBackoffBaseMs(rb.getBaseIntervalMs()==null?1000L:rb.getBaseIntervalMs());
            data.setBackoffMaxMs(rb.getMaxIntervalMs()==null?30000L:rb.getMaxIntervalMs());
            data.setBackoffJitter(rb.getJitterFactor()==null?0.0:rb.getJitterFactor());
        } else {
            data.setBackoffStrategy("exponential");
            data.setBackoffBaseMs(1000L);
            data.setBackoffMaxMs(30000L);
            data.setBackoffJitter(0.0);
        }
        data.setCallbackUrl(req.getCallbackUrl());
        data.setCreatedAt(OffsetDateTime.now());
        data.setUpdatedAt(OffsetDateTime.now());
        String normalized = (req.getMethod() + "|" + req.getUrl() + "|" + JsonUtil.toJson(req.getHeaders()) + "|" + JsonUtil.toJson(req.getQueryParams()) + "|" + JsonUtil.toJson(req.getBody()));
        data.setDedupeHash(HashUtil.sha256(normalized));
        data.setRequestData(JsonUtil.toJson(req));

        Integer maxRetry = req.getRetryBackoff()!=null && req.getRetryBackoff().getMaxRetryCount()!=null ? req.getRetryBackoff().getMaxRetryCount() : 5;

        TaskStateEntity state = new TaskStateEntity();
        state.setTaskId(taskId);
        state.setStatus("PENDING");
        state.setAttemptCount(0);
        state.setMaxRetryCount(maxRetry);
        state.setNextRunAt(OffsetDateTime.now());
        state.setCreatedAt(OffsetDateTime.now());
        state.setUpdatedAt(OffsetDateTime.now());

        // 2. 保存任务数据到数据库
        taskDataRepository.save(data);
        taskStateRepository.save(state);
        // 3. 提交任务到调度器（调度器负责创建状态记录）
        boolean submitted = taskScheduler.createAndSubmitTask(data, maxRetry);
        if (!submitted) {
            // 如果调度器提交失败，记录日志但不抛出异常，因为数据已经保存
            // 调度器会在后续扫描中自动处理这些PENDING状态的任务
            // 这里可以考虑记录到监控系统或告警
        }
        
        return taskId;
    }

    /**
     * 提交任务（支持指定任务ID和类型）
     * @param req 任务请求
     * @param taskId 指定的任务ID（如果为null则自动生成）
     * @param taskType 任务类型（NORMAL, CALLBACK等）
     * @param parentTaskId 父任务ID（用于回调任务等）
     * @return 任务ID
     */
    @Transactional
    public String submitWithIdAndType(SubmitTaskRequest req, String taskId, String taskType, String parentTaskId) {
        String tenantId = "default";
        
        // 如果指定了任务ID，检查是否已存在
        if (taskId != null) {
            var existing = taskDataRepository.findByTaskId(taskId);
            if (existing.isPresent()) {
                return existing.get().getTaskId();
            }
        } else {
            // 如果没有指定任务ID，检查幂等性
            if (req.getIdempotencyKey() != null) {
                var existing = taskDataRepository.findByIdempotencyKeyAndTenantId(req.getIdempotencyKey(), tenantId);
                if (existing.isPresent()) {
                    return existing.get().getTaskId();
                }
            }
            // 生成新的任务ID
            taskId = IdGenerator.newId("t");
        }
        
        // 1. 先写入任务数据到taskData表
        TaskDataEntity data = new TaskDataEntity();
        data.setTaskId(taskId);
        data.setTenantId(tenantId);
        data.setIdempotencyKey(req.getIdempotencyKey());
        data.setType(taskType != null ? taskType : "NORMAL");
        data.setParentTaskId(parentTaskId); // 设置父任务ID
        if (req.getRetryBackoff()!=null) {
            var rb = req.getRetryBackoff();
            data.setBackoffStrategy(rb.getStrategy()==null?"exponential":rb.getStrategy());
            data.setBackoffBaseMs(rb.getBaseIntervalMs()==null?1000L:rb.getBaseIntervalMs());
            data.setBackoffMaxMs(rb.getMaxIntervalMs()==null?30000L:rb.getMaxIntervalMs());
            data.setBackoffJitter(rb.getJitterFactor()==null?0.0:rb.getJitterFactor());
        } else {
            data.setBackoffStrategy("exponential");
            data.setBackoffBaseMs(1000L);
            data.setBackoffMaxMs(30000L);
            data.setBackoffJitter(0.0);
        }
        data.setCallbackUrl(req.getCallbackUrl());
        data.setCreatedAt(OffsetDateTime.now());
        data.setUpdatedAt(OffsetDateTime.now());
        String normalized = (req.getMethod() + "|" + req.getUrl() + "|" + JsonUtil.toJson(req.getHeaders()) + "|" + JsonUtil.toJson(req.getQueryParams()) + "|" + JsonUtil.toJson(req.getBody()));
        data.setDedupeHash(HashUtil.sha256(normalized));
        data.setRequestData(JsonUtil.toJson(req));

        Integer maxRetry = req.getRetryBackoff()!=null && req.getRetryBackoff().getMaxRetryCount()!=null ? req.getRetryBackoff().getMaxRetryCount() : 5;

        TaskStateEntity state = new TaskStateEntity();
        state.setTaskId(taskId);
        state.setStatus("PENDING");
        state.setAttemptCount(0);
        state.setMaxRetryCount(maxRetry);
        state.setNextRunAt(OffsetDateTime.now());
        state.setCreatedAt(OffsetDateTime.now());
        state.setUpdatedAt(OffsetDateTime.now());

        // 2. 保存任务数据到数据库
        taskDataRepository.save(data);
        taskStateRepository.save(state);

        // 3. 提交任务到调度器（调度器负责创建状态记录）
        boolean submitted = taskScheduler.createAndSubmitTask(data, maxRetry);
        if (!submitted) {
            // 如果调度器提交失败，记录日志但不抛出异常，因为数据已经保存
            // 调度器会在后续扫描中自动处理这些PENDING状态的任务
            // 这里可以考虑记录到监控系统或告警
        }
        
        return taskId;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(String taskId) {
        Optional<TaskDataEntity> dOpt = taskDataRepository.findByTaskId(taskId);
        if (dOpt.isEmpty()) return null;
        Optional<TaskStateEntity> sOpt = taskStateRepository.findByTaskId(taskId);
        if (sOpt.isEmpty()) return null;
        TaskDataEntity d = dOpt.get();
        TaskStateEntity s = sOpt.get();
        Map<String, Object> resp = new HashMap<>();
        resp.put("taskId", d.getTaskId());
        resp.put("status", s.getStatus());
        resp.put("attemptCount", s.getAttemptCount());
        resp.put("maxRetryCount", s.getMaxRetryCount());
        resp.put("responseData", d.getResponseData());
        resp.put("nextRunAt", s.getNextRunAt());
        resp.put("type", d.getType());
        // 回调任务状态（如存在）
        taskDataRepository.findTopByParentTaskIdOrderByCreatedAtDesc(taskId).ifPresent(cb -> {
            Map<String, Object> cbInfo = new HashMap<>();
            cbInfo.put("taskId", cb.getTaskId());
            // 同步查询其状态
            var st = taskStateRepository.findByTaskId(cb.getTaskId());
            cbInfo.put("status", st.map(com.experimental.proxy.core.persistence.entity.TaskStateEntity::getStatus).orElse(null));
            cbInfo.put("finishedAt", st.map(com.experimental.proxy.core.persistence.entity.TaskStateEntity::getFinishedAt).orElse(null));
            resp.put("callback", cbInfo);
        });
        Map<String, Object> backoff = new HashMap<>();
        backoff.put("strategy", d.getBackoffStrategy());
        backoff.put("baseIntervalMs", d.getBackoffBaseMs());
        backoff.put("maxIntervalMs", d.getBackoffMaxMs());
        backoff.put("jitterFactor", d.getBackoffJitter());
        resp.put("retryBackoff", backoff);
        return resp;
    }

    @Transactional
    public boolean cancel(String taskId) {
        // 通过调度器取消任务，调度器会处理具体的取消逻辑
        return taskScheduler.cancelTask(taskId);
    }
}


