 package com.experimental.proxy.core.http;

import com.experimental.proxy.core.executor.AsyncHttpExecutor;
import com.experimental.proxy.core.executor.HttpRequestData;
import com.experimental.proxy.core.executor.HttpResponseData;
import com.experimental.proxy.core.executor.HttpExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 基于WebFlux的异步HTTP执行器
 * 提供高性能异步HTTP请求处理能力
 */
@Component("webFluxHttpExecutor")
public class WebFluxHttpExecutor implements HttpExecutor, AsyncHttpExecutor {
    private static final Logger log = LoggerFactory.getLogger(WebFluxHttpExecutor.class);
    
    private final WebClient webClient;
    private final HttpRequestLimiter requestLimiter;
    
    public WebFluxHttpExecutor(WebClient webClient, HttpRequestLimiter requestLimiter) {
        this.webClient = webClient;
        this.requestLimiter = requestLimiter;
    }
    
    @Override
    public HttpResponseData execute(HttpRequestData request) throws Exception {
        log.debug("Executing HTTP request (sync fallback): {} {}", request.getMethod(), request.getUrl());
        
        // 同步方式：调用异步方法并阻塞等待结果
        try {
            return executeAsync(request).get();
        } catch (Exception e) {
            log.error("HTTP request execution failed: {} {}", request.getMethod(), request.getUrl(), e.getMessage());
            throw e;
        }
    }
    
    @Override
    public CompletableFuture<HttpResponseData> executeAsync(HttpRequestData request) {
        log.debug("Executing async HTTP request: {} {}", request.getMethod(), request.getUrl());
        
        return requestLimiter.limitRequest(executeRequest(request))
                .timeout(Duration.ofSeconds(30))
                .doOnSuccess(response -> 
                    log.debug("HTTP request completed: {} {} -> {}", 
                        request.getMethod(), request.getUrl(), response.getStatusCode()))
                .doOnError(error -> 
                    log.warn("HTTP request failed: {} {} -> {}", 
                        request.getMethod(), request.getUrl(), error.getMessage()))
                .toFuture();
    }
    
    /**
     * 执行HTTP请求
     */
    private Mono<HttpResponseData> executeRequest(HttpRequestData request) {
        // 构建请求
        WebClient.RequestBodySpec requestSpec = webClient
                .method(HttpMethod.valueOf(request.getMethod()))
                .uri(request.getUrl())
                .headers(headers -> addHeaders(headers, request.getHeaders()));
        
        // 设置请求体
        if (request.getBody() != null && !request.getBody().isEmpty()) {
            requestSpec.bodyValue(request.getBody());
        }
        
        // 执行请求并处理响应
        return requestSpec.retrieve()
                .toEntity(String.class)
                .map(responseEntity -> {
                    HttpResponseData responseData = new HttpResponseData();
                    responseData.setStatusCode(responseEntity.getStatusCode().value());
                    responseData.setBody(responseEntity.getBody());
                    return responseData;
                })
                .onErrorResume(WebClientResponseException.class, ex -> {
                    // 处理HTTP错误响应
                    HttpResponseData errorResponse = new HttpResponseData();
                    errorResponse.setStatusCode(ex.getStatusCode().value());
                    errorResponse.setBody(ex.getResponseBodyAsString());
                    return Mono.just(errorResponse);
                })
                .onErrorResume(Exception.class, ex -> {
                    // 处理其他异常
                    log.error("HTTP request execution failed", ex.getMessage());
                    HttpResponseData errorResponse = new HttpResponseData();
                    errorResponse.setStatusCode(500);
                    errorResponse.setBody("Internal Server Error: " + ex.getMessage());
                    return Mono.just(errorResponse);
                });
    }
    
    /**
     * 添加请求头
     */
    private void addHeaders(HttpHeaders headers, Map<String, String> requestHeaders) {
        if (requestHeaders != null) {
            requestHeaders.forEach(headers::add);
        }
        
        // 设置默认Content-Type
        if (!headers.containsKey(HttpHeaders.CONTENT_TYPE)) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        
        // 设置User-Agent
        if (!headers.containsKey(HttpHeaders.USER_AGENT)) {
            headers.set(HttpHeaders.USER_AGENT, "WebFluxHttpExecutor/1.0");
        }
    }
    
    @Override
    public String getExecutorType() {
        return "WebFlux";
    }
    
    @Override
    public AsyncHttpExecutor.ExecutorStats getStats() {
        return new WebFluxExecutorStats(
                requestLimiter.getActiveRequests(),
                requestLimiter.getTotalRequests(),
                requestLimiter.getRejectedRequests(),
                requestLimiter.getAvailablePermits(),
                requestLimiter.getMaxConcurrentRequests()
        );
    }
    
    /**
     * WebFlux执行器统计信息实现
     */
    private static class WebFluxExecutorStats implements AsyncHttpExecutor.ExecutorStats {
        private final int activeRequests;
        private final int totalRequests;
        private final int rejectedRequests;
        private final int availablePermits;
        private final int maxConcurrentRequests;
        
        public WebFluxExecutorStats(int activeRequests, int totalRequests, int rejectedRequests, 
                                   int availablePermits, int maxConcurrentRequests) {
            this.activeRequests = activeRequests;
            this.totalRequests = totalRequests;
            this.rejectedRequests = rejectedRequests;
            this.availablePermits = availablePermits;
            this.maxConcurrentRequests = maxConcurrentRequests;
        }
        
        @Override
        public int getActiveRequests() { return activeRequests; }
        
        @Override
        public int getTotalRequests() { return totalRequests; }
        
        @Override
        public int getRejectedRequests() { return rejectedRequests; }
        
        @Override
        public int getAvailablePermits() { return availablePermits; }
        
        @Override
        public int getMaxConcurrentRequests() { return maxConcurrentRequests; }
        
        @Override
        public double getUtilizationRate() {
            if (maxConcurrentRequests == 0) return 0.0;
            return (double) activeRequests / maxConcurrentRequests * 100;
        }
        
        @Override
        public String toString() {
            return String.format("WebFluxExecutorStats{active=%d, total=%d, rejected=%d, available=%d, max=%d, utilization=%.1f%%}",
                    activeRequests, totalRequests, rejectedRequests, availablePermits, maxConcurrentRequests, getUtilizationRate());
        }
    }
}
