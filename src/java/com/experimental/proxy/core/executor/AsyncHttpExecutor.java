package com.experimental.proxy.core.executor;

import java.util.concurrent.CompletableFuture;

/**
 * 异步HTTP执行器接口
 * 提供真正的异步HTTP请求处理能力
 */
public interface AsyncHttpExecutor {
    
    /**
     * 异步执行HTTP请求
     * @param request HTTP请求数据
     * @return 异步响应结果
     */
    CompletableFuture<HttpResponseData> executeAsync(HttpRequestData request);
    
    /**
     * 获取执行器类型
     * @return 执行器类型名称
     */
    String getExecutorType();
    
    /**
     * 获取执行器统计信息
     * @return 统计信息
     */
    ExecutorStats getStats();
    
    /**
     * 执行器统计信息接口
     */
    interface ExecutorStats {
        int getActiveRequests();
        int getTotalRequests();
        int getRejectedRequests();
        int getAvailablePermits();
        int getMaxConcurrentRequests();
        double getUtilizationRate();
    }
}
