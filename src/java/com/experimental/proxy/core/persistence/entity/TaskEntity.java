package com.experimental.proxy.core.persistence.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.Version;
import java.time.OffsetDateTime;

@Entity
@Table(name = "tasks")
public class TaskEntity {
    @Id
    private String taskId;

    private String tenantId;
    private String idempotencyKey;
    private String dedupeHash;

    private String status;

    @Version
    private Long version;

    private String type; // NORMAL, CALLBACK
    private String parentTaskId; // 对于 CALLBACK 任务，指向父任务
    private String callbackTaskId; // 对于 NORMAL 任务，指向生成的回调任务ID

    private Integer attemptCount;
    private Integer maxRetryCount;
    private OffsetDateTime nextRunAt;
    private String backoffStrategy; // fixed|linear|exponential|randomJitter
    private Long backoffBaseMs;
    private Long backoffMaxMs;
    private Double backoffJitter;

    private String leaseOwner;
    private OffsetDateTime leaseExpiresAt;
    private OffsetDateTime heartbeatAt;

    @Column(columnDefinition = "TEXT")
    private String requestData;

    @Column(columnDefinition = "TEXT")
    private String responseData;

    @Column(columnDefinition = "TEXT")
    private String lastError;

    private String callbackUrl;

    private OffsetDateTime expireAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private OffsetDateTime finishedAt;

    public String getBackoffStrategy() { return backoffStrategy; }
    public void setBackoffStrategy(String backoffStrategy) { this.backoffStrategy = backoffStrategy; }
    public Long getBackoffBaseMs() { return backoffBaseMs; }
    public void setBackoffBaseMs(Long backoffBaseMs) { this.backoffBaseMs = backoffBaseMs; }
    public Long getBackoffMaxMs() { return backoffMaxMs; }
    public void setBackoffMaxMs(Long backoffMaxMs) { this.backoffMaxMs = backoffMaxMs; }
    public Double getBackoffJitter() { return backoffJitter; }
    public void setBackoffJitter(Double backoffJitter) { this.backoffJitter = backoffJitter; }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getDedupeHash() {
        return dedupeHash;
    }

    public void setDedupeHash(String dedupeHash) {
        this.dedupeHash = dedupeHash;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public Integer getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(Integer attemptCount) {
        this.attemptCount = attemptCount;
    }

    public Integer getMaxRetryCount() {
        return maxRetryCount;
    }

    public void setMaxRetryCount(Integer maxRetryCount) {
        this.maxRetryCount = maxRetryCount;
    }

    public OffsetDateTime getNextRunAt() {
        return nextRunAt;
    }

    public void setNextRunAt(OffsetDateTime nextRunAt) {
        this.nextRunAt = nextRunAt;
    }

    public String getLeaseOwner() {
        return leaseOwner;
    }

    public void setLeaseOwner(String leaseOwner) {
        this.leaseOwner = leaseOwner;
    }

    public OffsetDateTime getLeaseExpiresAt() {
        return leaseExpiresAt;
    }

    public void setLeaseExpiresAt(OffsetDateTime leaseExpiresAt) {
        this.leaseExpiresAt = leaseExpiresAt;
    }

    public OffsetDateTime getHeartbeatAt() {
        return heartbeatAt;
    }

    public void setHeartbeatAt(OffsetDateTime heartbeatAt) {
        this.heartbeatAt = heartbeatAt;
    }

    public String getRequestData() {
        return requestData;
    }

    public void setRequestData(String requestData) {
        this.requestData = requestData;
    }

    public String getResponseData() {
        return responseData;
    }

    public void setResponseData(String responseData) {
        this.responseData = responseData;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public String getCallbackUrl() {
        return callbackUrl;
    }

    public void setCallbackUrl(String callbackUrl) {
        this.callbackUrl = callbackUrl;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getParentTaskId() { return parentTaskId; }
    public void setParentTaskId(String parentTaskId) { this.parentTaskId = parentTaskId; }
    public String getCallbackTaskId() { return callbackTaskId; }
    public void setCallbackTaskId(String callbackTaskId) { this.callbackTaskId = callbackTaskId; }

    public OffsetDateTime getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(OffsetDateTime expireAt) {
        this.expireAt = expireAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public OffsetDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(OffsetDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }
}


