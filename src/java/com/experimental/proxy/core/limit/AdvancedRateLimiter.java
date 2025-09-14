package com.experimental.proxy.core.limit;

public interface AdvancedRateLimiter {
    boolean tryAcquire(String url);
    void release(String url);
}


