package com.experimental.proxy.core.http;

import com.experimental.proxy.config.TaskProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * HTTP请求限流器
 * 控制同时执行的HTTP请求数量，防止资源耗尽
 */
@Component
public class HttpRequestLimiter {
    private static final Logger log = LoggerFactory.getLogger(HttpRequestLimiter.class);
    
    private final Semaphore semaphore;
    private final AtomicInteger activeRequests = new AtomicInteger(0);
    private final AtomicInteger totalRequests = new AtomicInteger(0);
    private final AtomicInteger rejectedRequests = new AtomicInteger(0);
    
    public HttpRequestLimiter(TaskProperties taskProperties) {
        int maxConcurrentRequests = taskProperties.getConcurrency().getMaxConcurrentRequests();
        this.semaphore = new Semaphore(maxConcurrentRequests);
        log.info("HttpRequestLimiter initialized with max concurrent requests: {}", maxConcurrentRequests);
    }
    
    /**
     * 尝试获取请求许可
     * @return 如果获取成功返回true，否则返回false
     */
    public boolean tryAcquire() {
        boolean acquired = semaphore.tryAcquire();
        if (acquired) {
            int active = activeRequests.incrementAndGet();
            int total = totalRequests.incrementAndGet();
            log.debug("Request permit acquired. Active: {}, Total: {}", active, total);
        } else {
            int rejected = rejectedRequests.incrementAndGet();
            log.warn("Request permit rejected. Active: {}, Rejected: {}", activeRequests.get(), rejected);
        }
        return acquired;
    }
    
    /**
     * 释放请求许可
     */
    public void release() {
        semaphore.release();
        int active = activeRequests.decrementAndGet();
        log.debug("Request permit released. Active: {}", active);
    }
    
    /**
     * 包装Mono，自动管理请求许可
     * @param requestMono 原始请求Mono
     * @param <T> 返回类型
     * @return 包装后的Mono
     */
    public <T> Mono<T> limitRequest(Mono<T> requestMono) {
        return Mono.fromCallable(() -> {
            if (!tryAcquire()) {
                throw new RuntimeException("HTTP request limit exceeded");
            }
            return null;
        })
        .then(requestMono)
        .doFinally(signalType -> release())
        .subscribeOn(Schedulers.boundedElastic());
    }
    
    /**
     * 获取当前活跃请求数
     */
    public int getActiveRequests() {
        return activeRequests.get();
    }
    
    /**
     * 获取总请求数
     */
    public int getTotalRequests() {
        return totalRequests.get();
    }
    
    /**
     * 获取被拒绝的请求数
     */
    public int getRejectedRequests() {
        return rejectedRequests.get();
    }
    
    /**
     * 获取可用许可数
     */
    public int getAvailablePermits() {
        return semaphore.availablePermits();
    }
    
    /**
     * 获取最大并发请求数
     */
    public int getMaxConcurrentRequests() {
        return semaphore.availablePermits() + activeRequests.get();
    }
}
