package com.experimental.proxy.core.callback;

import com.experimental.proxy.api.dto.SubmitTaskRequest;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.repository.TaskDataRepository;
import com.experimental.proxy.core.service.TaskService;
import com.experimental.proxy.util.IdGenerator;
import com.experimental.proxy.util.JsonUtil;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

@Component
public class CallbackTaskFactory {
    private final TaskService taskService;
    private final TaskDataRepository taskDataRepository;

    public CallbackTaskFactory(TaskService taskService, TaskDataRepository taskDataRepository) {
        this.taskService = taskService;
        this.taskDataRepository = taskDataRepository;
    }

    public String createIfNeeded(TaskDataEntity parent) {
        if (parent.getCallbackUrl() == null || parent.getCallbackUrl().isEmpty()) {
            return null;
        }
        if (parent.getCallbackTaskId() != null) {
            return parent.getCallbackTaskId();
        }

        // 生成回调任务ID（使用cb_前缀）
        String callbackTaskId = IdGenerator.newId("cb");
        
        // 构建回调请求数据
        Map<String, Object> payload = new HashMap<>();
        payload.put("taskId", parent.getTaskId());
        payload.put("responseData", parent.getResponseData());
        payload.put("lastError", parent.getLastError());

        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("X-Task-Id", parent.getTaskId());

        // 创建SubmitTaskRequest
        SubmitTaskRequest callbackRequest = new SubmitTaskRequest();
        callbackRequest.setUrl(parent.getCallbackUrl());
        callbackRequest.setMethod("POST");
        callbackRequest.setHeaders(headers);
        callbackRequest.setBody(JsonUtil.toJson(payload));
        callbackRequest.setIdempotencyKey("cb_" + parent.getTaskId()); // 使用父任务ID作为幂等键

        // 设置回调任务的重试配置（回调任务通常只需要少量重试）
        SubmitTaskRequest.RetryBackoff retryBackoff = new SubmitTaskRequest.RetryBackoff();
        retryBackoff.setMaxRetryCount(1); // 回调任务只重试1次
        retryBackoff.setStrategy("fixed");
        retryBackoff.setBaseIntervalMs(1000L);
        retryBackoff.setMaxIntervalMs(1000L);
        retryBackoff.setJitterFactor(0.0);
        callbackRequest.setRetryBackoff(retryBackoff);

        // 通过TaskService提交回调任务，指定任务ID、类型和父任务ID
        String actualCallbackTaskId = taskService.submitWithIdAndType(callbackRequest, callbackTaskId, "CALLBACK", parent.getTaskId());
        
        // 更新父任务的回调任务ID
        updateParentCallbackTaskId(parent.getTaskId(), actualCallbackTaskId);
        
        return actualCallbackTaskId;
    }

    /**
     * 更新父任务的回调任务ID
     */
    private void updateParentCallbackTaskId(String parentTaskId, String callbackTaskId) {
        taskDataRepository.findByTaskId(parentTaskId).ifPresent(parentTask -> {
            parentTask.setCallbackTaskId(callbackTaskId);
            parentTask.setUpdatedAt(OffsetDateTime.now());
            taskDataRepository.save(parentTask);
        });
    }
}


