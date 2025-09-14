package com.experimental.proxy.scheduler.handler;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskResult;

/**
 * 任务处理器接口
 * 定义任务执行的核心能力
 */
public interface TaskHandler {
    
    /**
     * 判断是否支持处理该任务
     * @param taskData 任务数据
     * @return 是否支持
     */
    boolean supports(TaskDataEntity taskData);
    
    /**
     * 执行任务
     * @param taskData 任务数据
     * @return 执行结果
     * @throws Exception 执行异常
     */
    TaskResult execute(TaskDataEntity taskData) throws Exception;
}
