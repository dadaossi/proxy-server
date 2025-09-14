package com.experimental.proxy.scheduler.handler;

import com.experimental.proxy.core.executor.AsyncHttpExecutor;
import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.core.executor.HttpRequestData;
import com.experimental.proxy.core.executor.HttpResponseData;
import com.experimental.proxy.core.limit.AdvancedRateLimiter;
import com.experimental.proxy.config.TaskProperties;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskResult;
import com.experimental.proxy.util.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * HTTP任务处理器
 * 处理HTTP请求类型的任务，根据配置智能选择同步或异步执行方式
 */
@Component
public class HttpTaskHandler implements TaskHandler {
    private static final Logger log = LoggerFactory.getLogger(HttpTaskHandler.class);

    private final HttpExecutorFactory executorFactory;
    private final AdvancedRateLimiter advancedRateLimiter;
    private final TaskProperties taskProperties;

    public HttpTaskHandler(HttpExecutorFactory executorFactory,
                           AdvancedRateLimiter advancedRateLimiter,
                           TaskProperties taskProperties) {
        this.executorFactory = executorFactory;
        this.advancedRateLimiter = advancedRateLimiter;
        this.taskProperties = taskProperties;
    }

    @Override
    public boolean supports(TaskDataEntity task) {
        // NORMAL/CB 均为 HTTP 任务，只要 requestData 含 method/url 即可
        try {
            Map<?, ?> req = JsonUtil.fromJson(task.getRequestData(), Map.class);
            return req != null && req.containsKey("method") && req.containsKey("url");
        } catch (Exception ignore) {
            return false;
        }
    }

    @Override
    public TaskResult execute(TaskDataEntity task) throws Exception {
        // 同步执行方式
        return executeSync(task);
    }
    
    /**
     * 同步执行HTTP任务
     */
    public TaskResult executeSync(TaskDataEntity task) throws Exception {
        Map<?, ?> req = JsonUtil.fromJson(task.getRequestData(), Map.class);
        HttpRequestData r = buildHttpRequest(req, task);
        String url = r.getUrl();

        if (!advancedRateLimiter.tryAcquire(url)) {
            log.info("task limited {}", task.getTaskId());
            return TaskResult.limited();
        }

        boolean locked = true;
        try {
            var resp = executorFactory.getHttpExecutor().execute(r);
            return buildSuccessResult(resp);
        } catch (Exception ex) {
            return TaskResult.failure(ex.getMessage());
        } finally {
            if (locked) {
                try { advancedRateLimiter.release(url); } catch (Exception ignore) {}
            }
        }
    }
    
    /**
     * 异步执行HTTP任务
     */
    public CompletableFuture<TaskResult> executeAsync(TaskDataEntity task) {
        Map<?, ?> req = JsonUtil.fromJson(task.getRequestData(), Map.class);
        HttpRequestData r = buildHttpRequest(req, task);
        String url = r.getUrl();

        if (!advancedRateLimiter.tryAcquire(url)) {
            log.info("task limited {}", task.getTaskId());
            return CompletableFuture.completedFuture(TaskResult.limited());
        }

        // 检查是否支持异步执行
        if (executorFactory.isAsyncSupported()) {
            log.debug("Using async HTTP executor for task: {}", task.getTaskId());
            return executorFactory.getAsyncHttpExecutor().executeAsync(r)
                    .thenApply(resp -> {
                        try {
                            advancedRateLimiter.release(url);
                        } catch (Exception ignore) {}
                        return buildSuccessResult(resp);
                    })
                    .exceptionally(ex -> {
                        try {
                            advancedRateLimiter.release(url);
                        } catch (Exception ignore) {}
                        return TaskResult.failure(ex.getMessage());
                    });
        } else {
            // 回退到同步执行
            log.debug("Async not supported, falling back to sync execution for task: {}", task.getTaskId());
            try {
                var resp = executorFactory.getHttpExecutor().execute(r);
                try {
                    advancedRateLimiter.release(url);
                } catch (Exception ignore) {}
                return CompletableFuture.completedFuture(buildSuccessResult(resp));
            } catch (Exception ex) {
                try {
                    advancedRateLimiter.release(url);
                } catch (Exception ignore) {}
                return CompletableFuture.completedFuture(TaskResult.failure(ex.getMessage()));
            }
        }
    }
    
    /**
     * 构建HTTP请求数据
     */
    private HttpRequestData buildHttpRequest(Map<?, ?> req, TaskDataEntity task) {
        HttpRequestData r = new HttpRequestData();
        Object methodVal = req.containsKey("method") ? req.get("method") : "GET";
        r.setMethod(String.valueOf(methodVal));
        String url = String.valueOf(req.get("url"));
        r.setUrl(url);

        Object headers = req.get("headers");
        if (headers instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, String> h = (Map<String, String>) headers;
            r.setHeaders(h);
        }
        Object query = req.get("queryParams");
        if (query instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, String> q = (Map<String, String>) query;
            r.setQuery(q);
        }
        Object body = req.get("body");
        r.setBody(body == null ? null : JsonUtil.toJson(body));
        Object timeout = req.get("timeoutMs");
        long defaultTimeout = taskProperties.getExecution().getDefaultTimeoutMs();
        r.setTimeoutMs(timeout == null ? defaultTimeout : Long.parseLong(String.valueOf(timeout)));
        
        return r;
    }
    
    /**
     * 构建成功结果
     */
    private TaskResult buildSuccessResult(HttpResponseData resp) {
        java.util.HashMap<String, Object> result = new java.util.HashMap<>();
        result.put("status", resp.getStatusCode());
        result.put("body", resp.getBody());
        return TaskResult.success(JsonUtil.toJson(result));
    }
    
    /**
     * 检查是否支持异步执行
     */
    public boolean isAsyncSupported() {
        return executorFactory.isAsyncSupported();
    }
    
    /**
     * 获取执行器类型
     */
    public String getExecutorType() {
        return executorFactory.getExecutorType();
    }
}
