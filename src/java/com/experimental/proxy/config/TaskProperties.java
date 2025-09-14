package com.experimental.proxy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "task")
public class TaskProperties {
    private Retry retry = new Retry();
    private Lease lease = new Lease();
    private Concurrency concurrency = new Concurrency();
    private Queue queue = new Queue();
    private Scan scan = new Scan();
    private Execution execution = new Execution();
    private Delay delay = new Delay();
    private RateLimit rateLimit = new RateLimit();

    public Retry getRetry() { return retry; }
    public void setRetry(Retry retry) { this.retry = retry; }
    public Lease getLease() { return lease; }
    public void setLease(Lease lease) { this.lease = lease; }
    public Concurrency getConcurrency() { return concurrency; }
    public void setConcurrency(Concurrency concurrency) { this.concurrency = concurrency; }
    public Queue getQueue() { return queue; }
    public void setQueue(Queue queue) { this.queue = queue; }
    public Scan getScan() { return scan; }
    public void setScan(Scan scan) { this.scan = scan; }
    public Execution getExecution() { return execution; }
    public void setExecution(Execution execution) { this.execution = execution; }
    public Delay getDelay() { return delay; }
    public void setDelay(Delay delay) { this.delay = delay; }
    public RateLimit getRateLimit() { return rateLimit; }
    public void setRateLimit(RateLimit rateLimit) { this.rateLimit = rateLimit; }

    public static class Retry {
        private int maxRetryCount = 0;
        private long baseIntervalMs = 1000;
        private long maxIntervalMs = 30000;
        private double jitterFactor = 0.5;
        private String strategy = "exponential"; // 退避策略默认值
        private long minRetrySeconds = 1; // 最小重试间隔秒

        public int getMaxRetryCount() { return maxRetryCount; }
        public void setMaxRetryCount(int maxRetryCount) { this.maxRetryCount = maxRetryCount; }
        public long getBaseIntervalMs() { return baseIntervalMs; }
        public void setBaseIntervalMs(long baseIntervalMs) { this.baseIntervalMs = baseIntervalMs; }
        public long getMaxIntervalMs() { return maxIntervalMs; }
        public void setMaxIntervalMs(long maxIntervalMs) { this.maxIntervalMs = maxIntervalMs; }
        public double getJitterFactor() { return jitterFactor; }
        public void setJitterFactor(double jitterFactor) { this.jitterFactor = jitterFactor; }
        public String getStrategy() { return strategy; }
        public void setStrategy(String strategy) { this.strategy = strategy; }
        public long getMinRetrySeconds() { return minRetrySeconds; }
        public void setMinRetrySeconds(long minRetrySeconds) { this.minRetrySeconds = minRetrySeconds; }
    }

    public static class Lease {
        private long ttlMs = 60000;
        private long heartbeatMs = 10000;
        private long schedulingTtlMs = 120000;

        public long getTtlMs() { return ttlMs; }
        public void setTtlMs(long ttlMs) { this.ttlMs = ttlMs; }
        public long getHeartbeatMs() { return heartbeatMs; }
        public void setHeartbeatMs(long heartbeatMs) { this.heartbeatMs = heartbeatMs; }
        public long getSchedulingTtlMs() { return schedulingTtlMs; }
        public void setSchedulingTtlMs(long schedulingTtlMs) { this.schedulingTtlMs = schedulingTtlMs; }
    }

    public static class Concurrency {
        private int httpWorkers = 4;           // HTTP工作线程数
        private int callbackWorkers = 2;       // 回调工作线程数
        private int maxConcurrentRequests = 100; // 最大并发HTTP请求数
        private int connectionPoolSize = 200;  // HTTP连接池大小

        public int getHttpWorkers() { return httpWorkers; }
        public void setHttpWorkers(int httpWorkers) { this.httpWorkers = httpWorkers; }
        public int getCallbackWorkers() { return callbackWorkers; }
        public void setCallbackWorkers(int callbackWorkers) { this.callbackWorkers = callbackWorkers; }
        public int getMaxConcurrentRequests() { return maxConcurrentRequests; }
        public void setMaxConcurrentRequests(int maxConcurrentRequests) { this.maxConcurrentRequests = maxConcurrentRequests; }
        public int getConnectionPoolSize() { return connectionPoolSize; }
        public void setConnectionPoolSize(int connectionPoolSize) { this.connectionPoolSize = connectionPoolSize; }
    }

    public static class Queue {
        private int capacity = 10000;

        public int getCapacity() { return capacity; }
        public void setCapacity(int capacity) { this.capacity = capacity; }
    }

    public static class Scan {
        private int pageSize = 100;

        public int getPageSize() { return pageSize; }
        public void setPageSize(int pageSize) { this.pageSize = pageSize; }
    }

    public static class Execution {
        private long leaseSeconds = 300; // 置位 RUNNING 后的续租秒数
        private long defaultTimeoutMs = 30000; // 默认 HTTP 超时

        public long getLeaseSeconds() { return leaseSeconds; }
        public void setLeaseSeconds(long leaseSeconds) { this.leaseSeconds = leaseSeconds; }
        public long getDefaultTimeoutMs() { return defaultTimeoutMs; }
        public void setDefaultTimeoutMs(long defaultTimeoutMs) { this.defaultTimeoutMs = defaultTimeoutMs; }
    }

    public static class Delay {
        private long queueFullBackoffSeconds = 1; // 队列满后的回退秒数
        private long executorSaturatedBackoffMs = 100; // 执行线程池饱和后的本地回退毫秒

        public long getQueueFullBackoffSeconds() { return queueFullBackoffSeconds; }
        public void setQueueFullBackoffSeconds(long queueFullBackoffSeconds) { this.queueFullBackoffSeconds = queueFullBackoffSeconds; }
        public long getExecutorSaturatedBackoffMs() { return executorSaturatedBackoffMs; }
        public void setExecutorSaturatedBackoffMs(long executorSaturatedBackoffMs) { this.executorSaturatedBackoffMs = executorSaturatedBackoffMs; }
    }

    public static class RateLimit {
        private String limiterMode = "concurrency"; // concurrency|token|window|concurrency+token
        private int permitsPerSecond = 10;
        private int perHostMaxConcurrent = 4; // 每个主机的最大并发请求数
        private long limitedRetrySeconds = 1; // 触发限流后的回退秒数

        public String getLimiterMode() { return limiterMode; }
        public void setLimiterMode(String limiterMode) { this.limiterMode = limiterMode; }
        public int getPermitsPerSecond() { return permitsPerSecond; }
        public void setPermitsPerSecond(int permitsPerSecond) { this.permitsPerSecond = permitsPerSecond; }
        public int getPerHostMaxConcurrent() { return perHostMaxConcurrent; }
        public void setPerHostMaxConcurrent(int perHostMaxConcurrent) { this.perHostMaxConcurrent = perHostMaxConcurrent; }
        public long getLimitedRetrySeconds() { return limitedRetrySeconds; }
        public void setLimitedRetrySeconds(long limitedRetrySeconds) { this.limitedRetrySeconds = limitedRetrySeconds; }
    }
}


