package com.experimental.proxy.scheduler.core;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskResult;

/**
 * 任务Job接口
 * 定义调度器特定的任务执行逻辑
 */
public interface TaskJob {
    
    /**
     * 执行任务
     * @param taskData 任务数据
     * @param context 执行上下文
     * @return 任务执行结果
     */
    TaskResult execute(TaskDataEntity taskData, TaskExecutionContext context);
    
    /**
     * 处理任务成功后的操作
     * @param taskData 任务数据
     * @param result 执行结果
     * @param context 执行上下文
     */
    void onSuccess(TaskDataEntity taskData, TaskResult result, TaskExecutionContext context);
    
    /**
     * 处理任务失败后的操作
     * @param taskData 任务数据
     * @param error 错误信息
     * @param context 执行上下文
     */
    void onFailure(TaskDataEntity taskData, String error, TaskExecutionContext context);
    
    /**
     * 处理任务重试
     * @param taskData 任务数据
     * @param error 错误信息
     * @param attemptCount 当前尝试次数
     * @param context 执行上下文
     */
    void onRetry(TaskDataEntity taskData, String error, int attemptCount, TaskExecutionContext context);
}
