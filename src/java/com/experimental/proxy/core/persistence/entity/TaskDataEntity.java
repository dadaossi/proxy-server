package com.experimental.proxy.core.persistence.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "task_data")
public class TaskDataEntity {
    @Id
    private String taskId;

    private String tenantId;
    private String idempotencyKey;
    private String dedupeHash;

    private String type; // NORMAL, CALLBACK
    private String parentTaskId;
    private String callbackTaskId;

    @Column(columnDefinition = "TEXT")
    private String requestData; // method/url/headers/query/body/timeout

    @Column(columnDefinition = "TEXT")
    private String responseData;

    @Column(columnDefinition = "TEXT")
    private String lastError;

    private String callbackUrl;

    private String backoffStrategy; // fixed|linear|exponential|randomJitter
    private Long backoffBaseMs;
    private Long backoffMaxMs;
    private Double backoffJitter;

    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getDedupeHash() { return dedupeHash; }
    public void setDedupeHash(String dedupeHash) { this.dedupeHash = dedupeHash; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getParentTaskId() { return parentTaskId; }
    public void setParentTaskId(String parentTaskId) { this.parentTaskId = parentTaskId; }
    public String getCallbackTaskId() { return callbackTaskId; }
    public void setCallbackTaskId(String callbackTaskId) { this.callbackTaskId = callbackTaskId; }
    public String getRequestData() { return requestData; }
    public void setRequestData(String requestData) { this.requestData = requestData; }
    public String getResponseData() { return responseData; }
    public void setResponseData(String responseData) { this.responseData = responseData; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public String getCallbackUrl() { return callbackUrl; }
    public void setCallbackUrl(String callbackUrl) { this.callbackUrl = callbackUrl; }
    public String getBackoffStrategy() { return backoffStrategy; }
    public void setBackoffStrategy(String backoffStrategy) { this.backoffStrategy = backoffStrategy; }
    public Long getBackoffBaseMs() { return backoffBaseMs; }
    public void setBackoffBaseMs(Long backoffBaseMs) { this.backoffBaseMs = backoffBaseMs; }
    public Long getBackoffMaxMs() { return backoffMaxMs; }
    public void setBackoffMaxMs(Long backoffMaxMs) { this.backoffMaxMs = backoffMaxMs; }
    public Double getBackoffJitter() { return backoffJitter; }
    public void setBackoffJitter(Double backoffJitter) { this.backoffJitter = backoffJitter; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}


