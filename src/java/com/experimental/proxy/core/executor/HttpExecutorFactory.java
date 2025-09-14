package com.experimental.proxy.core.executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * HTTP执行器工厂
 * 根据配置智能选择同步或异步执行方式
 */
@Component
public class HttpExecutorFactory {
    private static final Logger log = LoggerFactory.getLogger(HttpExecutorFactory.class);
    
    private final HttpExecutor httpExecutor;
    private final AsyncHttpExecutor asyncHttpExecutor;
    
    public HttpExecutorFactory(HttpExecutor httpExecutor, AsyncHttpExecutor asyncHttpExecutor) {
        this.httpExecutor = httpExecutor;
        this.asyncHttpExecutor = asyncHttpExecutor;
    }
    
    /**
     * 获取HTTP执行器
     */
    public HttpExecutor getHttpExecutor() {
        return httpExecutor;
    }
    
    /**
     * 获取异步HTTP执行器
     */
    public AsyncHttpExecutor getAsyncHttpExecutor() {
        return asyncHttpExecutor;
    }
    
    /**
     * 检查是否支持异步执行
     */
    public boolean isAsyncSupported() {
        if (asyncHttpExecutor == null) {
            return false;
        }
        // 检查执行器类型，只有WebFlux支持真正的异步
        String executorType = asyncHttpExecutor.getExecutorType();
        return "WebFlux".equals(executorType);
    }
    
    /**
     * 获取执行器类型
     */
    public String getExecutorType() {
        if (asyncHttpExecutor != null) {
            return asyncHttpExecutor.getExecutorType();
        }
        return httpExecutor.getClass().getSimpleName();
    }
    
    /**
     * 获取执行器统计信息
     */
    public ExecutorStats getStats() {
        if (asyncHttpExecutor != null) {
            return new ExecutorStats(
                asyncHttpExecutor.getStats(),
                true
            );
        } else {
            return new ExecutorStats(
                null,
                false
            );
        }
    }
    
    /**
     * 执行器统计信息
     */
    public static class ExecutorStats {
        private final AsyncHttpExecutor.ExecutorStats asyncStats;
        private final boolean asyncSupported;
        
        public ExecutorStats(AsyncHttpExecutor.ExecutorStats asyncStats, boolean asyncSupported) {
            this.asyncStats = asyncStats;
            this.asyncSupported = asyncSupported;
        }
        
        public boolean isAsyncSupported() {
            return asyncSupported;
        }
        
        public int getActiveRequests() {
            return asyncStats != null ? asyncStats.getActiveRequests() : 0;
        }
        
        public int getTotalRequests() {
            return asyncStats != null ? asyncStats.getTotalRequests() : 0;
        }
        
        public int getRejectedRequests() {
            return asyncStats != null ? asyncStats.getRejectedRequests() : 0;
        }
        
        public int getAvailablePermits() {
            return asyncStats != null ? asyncStats.getAvailablePermits() : 0;
        }
        
        public int getMaxConcurrentRequests() {
            return asyncStats != null ? asyncStats.getMaxConcurrentRequests() : 0;
        }
        
        public double getUtilizationRate() {
            return asyncStats != null ? asyncStats.getUtilizationRate() : 0.0;
        }
    }
}
