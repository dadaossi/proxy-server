package com.experimental.proxy.core.limit;

import com.experimental.proxy.config.TaskProperties;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

public class ResilienceRateLimiterImpl implements AdvancedRateLimiter {
    private final Map<String, Semaphore> hostToSemaphore = new ConcurrentHashMap<>();
    private final Map<String, RateLimiter> hostToRateLimiter = new ConcurrentHashMap<>();
    private final int perHostMax;
    private final int permitsPerSecond;
    private final String mode;

    public ResilienceRateLimiterImpl(TaskProperties props) {
        this.perHostMax = Math.max(1, props.getRateLimit().getPerHostMaxConcurrent());
        this.permitsPerSecond = Math.max(1, props.getRateLimit().getPermitsPerSecond());
        this.mode = props.getRateLimit().getLimiterMode();
    }

    private String hostFromUrl(String url) {
        try {
            return URI.create(url).getHost();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private RateLimiter rateLimiterFor(String host) {
        return hostToRateLimiter.computeIfAbsent(host, h -> {
            RateLimiterConfig cfg = RateLimiterConfig.custom()
                    .limitRefreshPeriod(Duration.ofSeconds(1))
                    .limitForPeriod(permitsPerSecond)
                    .timeoutDuration(Duration.ZERO)
                    .build();
            return RateLimiter.of(h, cfg);
        });
    }

    @Override
    public boolean tryAcquire(String url) {
        String host = hostFromUrl(url);
        boolean ok = true;
        boolean concurrency =true;
        if (mode.contains("concurrency")) {
            Semaphore sem = hostToSemaphore.computeIfAbsent(host, h -> new Semaphore(perHostMax));
            concurrency = sem.tryAcquire();
            ok = concurrency && ok;
        }
        if (mode.contains("token") || mode.contains("window")) {
            ok = rateLimiterFor(host).acquirePermission() && ok;
        }
        if (!ok && concurrency) {
            if (mode.contains("concurrency")) {
                Semaphore sem = hostToSemaphore.get(host);
                if (sem != null) sem.release();
            }
        }
        return ok;
    }

    @Override
    public void release(String url) {
        if (!mode.contains("concurrency")) return;
        String host = hostFromUrl(url);
        Semaphore sem = hostToSemaphore.get(host);
        if (sem != null) sem.release();
    }
}


