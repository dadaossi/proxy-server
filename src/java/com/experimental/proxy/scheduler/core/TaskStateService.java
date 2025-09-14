package com.experimental.proxy.scheduler.core;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.entity.TaskStateEntity;

/**
 * 任务状态服务接口
 * 提供任务状态变更的原子操作
 */
public interface TaskStateService {
    
    /**
     * 标记任务为运行中
     * @param taskId 任务ID
     * @param leaseSeconds 租约秒数
     * @return 任务状态实体，如果无法标记则返回null
     */
    TaskStateEntity markRunning(String taskId, long leaseSeconds);
    
    /**
     * 标记任务等待重试
     * @param taskId 任务ID
     * @param delaySeconds 延迟秒数
     * @param lastError 最后错误信息
     * @param nextAttempt 下次尝试次数
     */
    void markWaitingRetry(String taskId, long delaySeconds, String lastError, Integer nextAttempt);
    
    /**
     * 标记任务成功
     * @param taskId 任务ID
     * @param responseData 响应数据
     */
    void markSucceeded(String taskId, String responseData);
    
    /**
     * 标记任务失败
     * @param taskId 任务ID
     * @param lastError 错误信息
     */
    void markFailed(String taskId, String lastError);
    
    /**
     * 附加回调任务ID到父任务
     * @param parentTaskId 父任务ID
     * @param callbackTaskId 回调任务ID
     */
    void attachCallbackTaskId(String parentTaskId, String callbackTaskId);
    
    /**
     * 标记任务为调度中
     * @param taskId 任务ID
     * @param schedulingTtlMs 调度TTL毫秒数
     */
    void markScheduling(String taskId, long schedulingTtlMs);
    
    /**
     * 释放过期租约
     * @param taskId 任务ID
     */
    void releaseExpiredLease(String taskId);
}
