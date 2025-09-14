package com.experimental.proxy.scheduler.core;

/**
 * 任务调度器顶层接口
 * 定义任务调度的核心能力：启动、停止、调度任务、释放过期租约
 */
public interface TaskScheduler {
    
    /**
     * 启动调度器
     */
    void start();
    
    /**
     * 停止调度器
     */
    void stop();
    
    /**
     * 调度器是否正在运行
     */
    boolean isRunning();
    
    /**
     * 获取调度器类型
     */
    String getType();
    
    /**
     * 创建并提交任务到调度器
     * @param taskData 任务数据
     * @param maxRetryCount 最大重试次数
     * @return 是否成功提交
     */
    boolean createAndSubmitTask(com.experimental.proxy.core.persistence.entity.TaskDataEntity taskData, Integer maxRetryCount);
    
    /**
     * 取消任务
     * @param taskId 任务ID
     * @return 是否成功取消
     */
    boolean cancelTask(String taskId);
}
