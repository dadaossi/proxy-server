package com.experimental.proxy.scheduler.core;

import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.limit.AdvancedRateLimiter;
import com.experimental.proxy.config.TaskProperties;
import com.experimental.proxy.scheduler.handler.TaskHandler;

import java.util.List;
import java.util.Map;

/**
 * 任务执行上下文
 * 包含任务执行所需的所有依赖和配置
 */
public class TaskExecutionContext {
    private final HttpExecutor httpExecutor;
    private final AdvancedRateLimiter rateLimiter;
    private final TaskProperties taskProperties;
    private final List<TaskHandler> handlers;
    private final TaskStateService taskStateService;
    private final Map<String, Object> schedulerContext;
    
    public TaskExecutionContext(HttpExecutor httpExecutor,
                               AdvancedRateLimiter rateLimiter,
                               TaskProperties taskProperties,
                               List<TaskHandler> handlers,
                               TaskStateService taskStateService,
                               Map<String, Object> schedulerContext) {
        this.httpExecutor = httpExecutor;
        this.rateLimiter = rateLimiter;
        this.taskProperties = taskProperties;
        this.handlers = handlers;
        this.taskStateService = taskStateService;
        this.schedulerContext = schedulerContext;
    }
    
    public HttpExecutor getHttpExecutor() {
        return httpExecutor;
    }
    
    public AdvancedRateLimiter getRateLimiter() {
        return rateLimiter;
    }
    
    public TaskProperties getTaskProperties() {
        return taskProperties;
    }
    
    public List<TaskHandler> getHandlers() {
        return handlers;
    }
    
    public TaskStateService getTaskStateService() {
        return taskStateService;
    }
    
    public Map<String, Object> getSchedulerContext() {
        return schedulerContext;
    }
    
    @SuppressWarnings("unchecked")
    public <T> T getSchedulerContext(String key, Class<T> type) {
        Object value = schedulerContext.get(key);
        if (value != null && type.isAssignableFrom(value.getClass())) {
            return (T) value;
        }
        return null;
    }
}
