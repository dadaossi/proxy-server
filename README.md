# 异步HTTP代理任务调度系统设计文档

## 1. 系统概述与核心功能

### 1.1 项目目标

本项目旨在构建一个高性能、高可靠性的异步HTTP代理任务调度系统，支持大规模HTTP请求的异步处理、智能重试、限流控制和企业级监控。

### 1.2 核心功能详解

#### 1.2.1 HTTP任务定义与提交

系统支持通过REST API提交HTTP任务，任务定义包含以下核心要素：

```json
{
  "url": "https://api.example.com/data",
  "method": "POST",
  "headers": {
    "Content-Type": "application/json",
    "Authorization": "Bearer token"
  },
  "queryParams": {
    "page": "1",
    "size": "10"
  },
  "body": "{\"key\": \"value\"}",
  "timeoutMs": 30000,
  "idempotencyKey": "unique-key-123",
  "callbackUrl": "https://callback.example.com/notify",
  "retryBackoff": {
    "maxRetryCount": 5,
    "strategy": "exponential",
    "baseIntervalMs": 1000,
    "maxIntervalMs": 30000,
    "jitterFactor": 0.5,
    "minRetrySeconds": 1
  },
  "rateLimitConfig": {
    "limiterMode": "concurrency+token",
    "permitsPerSecond": 100,
    "perHostMaxConcurrent": 10,
    "limitedRetrySeconds": 1
  }
}
```

**任务属性说明**：
- **url**: 目标HTTP服务地址
- **method**: HTTP方法（GET、POST、PUT、DELETE等）
- **headers**: 请求头信息
- **queryParams**: URL查询参数
- **body**: 请求体内容
- **timeoutMs**: 请求超时时间（毫秒）
- **idempotencyKey**: 幂等键，防止重复提交
- **callbackUrl**: 任务完成后的回调地址

**重试退避策略配置（retryBackoff）**：
- **maxRetryCount**: 最大重试次数（默认5次）
- **strategy**: 退避策略类型（exponential/fixed/linear）
- **baseIntervalMs**: 基础重试间隔（毫秒）
- **maxIntervalMs**: 最大重试间隔（毫秒）
- **jitterFactor**: 抖动因子（0-1，增加随机性）
- **minRetrySeconds**: 最小重试间隔（秒）

**限流策略配置（rateLimitConfig）**：
- **limiterMode**: 限流模式（concurrency/token/concurrency+token）
- **permitsPerSecond**: 每秒允许的请求数
- **perHostMaxConcurrent**: 每个主机的最大并发数
- **limitedRetrySeconds**: 限流时的重试间隔（秒）

#### 1.2.2 智能重试机制

系统提供多种退避策略，确保任务在失败时能够智能重试：

**重试配置**：
```json
{
  "retryBackoff": {
    "maxRetryCount": 5,
    "strategy": "exponential",
    "baseIntervalMs": 1000,
    "maxIntervalMs": 30000,
    "jitterFactor": 0.5,
    "minRetrySeconds": 1
  }
}
```

**退避策略类型**：
- **fixed**: 固定间隔重试
  ```java
  nextInterval = baseIntervalMs;
  ```

- **exponential**: 指数退避（推荐）
  ```java
  nextInterval = Math.min(baseIntervalMs * Math.pow(2, attemptCount), maxIntervalMs);
  ```

- **linear**: 线性增长
  ```java
  nextInterval = Math.min(baseIntervalMs * (attemptCount + 1), maxIntervalMs);
  ```

**抖动机制**：
```java
jitter = (Math.random() - 0.5) * 2 * jitterFactor;
finalInterval = nextInterval * (1 + jitter);
```

#### 1.2.3 限流策略

系统提供多层次的限流控制，防止系统过载：

**限流配置**：
```json
{
  "rateLimitConfig": {
    "limiterMode": "concurrency+token",
    "permitsPerSecond": 100,
    "perHostMaxConcurrent": 10,
    "limitedRetrySeconds": 1
  }
}
```

**限流模式**：
- **none**: 不限流
- **concurrency**: 并发限流（基于Semaphore）
- **token**: 令牌桶限流（基于Resilience4j RateLimiter）
- **concurrency+token**: 并发+令牌桶双重限流

**限流实现**：
```java
// 并发限流：基于Semaphore
Semaphore sem = hostToSemaphore.computeIfAbsent(host, h -> new Semaphore(perHostMax));
boolean concurrency = sem.tryAcquire();

// 令牌桶限流：基于Resilience4j RateLimiter
boolean token = rateLimiterFor(host).acquirePermission();

// 双重限流：两者都通过才算成功
boolean success = concurrency && token;
```

#### 1.2.4 回调功能

系统支持任务完成后的回调通知机制，通过创建独立的回调任务来实现：

**回调机制**：
- **任务化回调**: 将回调作为独立任务处理，支持重试和状态跟踪
- **条件创建**: 仅当任务参数中包含callbackUrl时才创建回调任务
- **独立调度**: 回调任务由调度器统一管理，支持重试机制
- **状态关联**: 回调任务与原始任务通过parentTaskId关联

**回调任务创建条件**：
```java
public String createIfNeeded(TaskDataEntity parent) {
    // 1. 检查是否有回调URL
    if (parent.getCallbackUrl() == null || parent.getCallbackUrl().isEmpty()) {
        return null;
    }
    
    // 2. 检查是否已存在回调任务
    if (parent.getCallbackTaskId() != null) {
        return parent.getCallbackTaskId();
    }
    
    // 3. 通过TaskService创建新的回调任务
    SubmitTaskRequest callbackRequest = buildCallbackRequest(parent);
    String callbackTaskId = taskService.submit(callbackRequest);
    
    // 4. 更新父任务的回调任务ID
    updateParentCallbackTaskId(parent.getTaskId(), callbackTaskId);
    
    return callbackTaskId;
}
```

**回调任务数据结构**：
```java
// 构建回调请求数据
Map<String, Object> payload = new HashMap<>();
payload.put("taskId", parent.getTaskId());
payload.put("responseData", parent.getResponseData());
payload.put("lastError", parent.getLastError());

Map<String, String> headers = new HashMap<>();
headers.put("Content-Type", "application/json");
headers.put("X-Task-Id", parent.getTaskId());

// 创建SubmitTaskRequest
SubmitTaskRequest callbackRequest = new SubmitTaskRequest();
callbackRequest.setUrl(parent.getCallbackUrl());
callbackRequest.setMethod("POST");
callbackRequest.setHeaders(headers);
callbackRequest.setBody(JsonUtil.toJson(payload));
callbackRequest.setIdempotencyKey("callback_" + parent.getTaskId());

// 设置回调任务的重试配置
SubmitTaskRequest.RetryBackoff retryBackoff = new SubmitTaskRequest.RetryBackoff();
retryBackoff.setMaxRetryCount(1); // 回调任务只重试1次
retryBackoff.setStrategy("fixed");
callbackRequest.setRetryBackoff(retryBackoff);
```

**回调请求格式**：
```json
{
  "taskId": "t_1757846569110_fd1e145680bf8cd4",
  "responseData": "{\"result\": \"success\"}",
  "lastError": null
}
```

**回调任务特性**：
- **任务类型**: CALLBACK
- **重试次数**: 默认1次（可配置）
- **继承配置**: 继承父任务的重试策略配置
- **状态跟踪**: 独立的任务状态管理
- **关联查询**: 可通过parentTaskId查询回调任务状态

**回调处理流程**：
```java
// 1. 任务执行完成（成功或失败）
public void onSuccess(TaskDataEntity taskData, TaskResult result, TaskExecutionContext context) {
    // 2. 更新任务状态
    context.getTaskStateService().markSucceeded(taskId, result.getResponseData());
    
    // 3. 通过TaskService创建回调任务
    callbackTaskFactory.createIfNeeded(taskData);
}

public void onFailure(TaskDataEntity taskData, String error, TaskExecutionContext context) {
    // 2. 更新任务状态
    context.getTaskStateService().markFailed(taskId, error);
    
    // 3. 通过TaskService创建回调任务（失败时也会创建回调）
    callbackTaskFactory.createIfNeeded(taskData);
}
```

**回调任务查询**：
```java
// 查询原始任务时包含回调任务状态
taskDataRepository.findTopByParentTaskIdOrderByCreatedAtDesc(taskId).ifPresent(cb -> {
    Map<String, Object> cbInfo = new HashMap<>();
    cbInfo.put("taskId", cb.getTaskId());
    cbInfo.put("status", callbackTaskStatus);
    cbInfo.put("finishedAt", callbackTaskFinishedAt);
    resp.put("callback", cbInfo);
});
```

#### 1.2.5 任务状态管理

系统提供完整的任务生命周期管理：

**任务状态流转**：
```
PENDING → SCHEDULING → RUNNING → SUCCEEDED
    ↓         ↓           ↓
WAITING_RETRY ← FAILED ← EXPIRED
    ↓
CANCELLED
```

**状态说明**：
- **PENDING**: 任务已提交，等待调度
- **SCHEDULING**: 任务正在被调度器处理
- **RUNNING**: 任务正在执行中
- **SUCCEEDED**: 任务执行成功
- **FAILED**: 任务执行失败
- **WAITING_RETRY**: 等待重试
- **EXPIRED**: 任务已过期
- **CANCELLED**: 任务已取消

#### 1.2.6 多调度器支持

系统支持两种调度器实现，适应不同场景需求：

**LocalTaskScheduler（本地调度器）**：
- 基于内存队列的高性能调度
- 适合单机部署，微秒级延迟
- 支持高并发任务处理
- 自动故障恢复和租约管理

**QuartzTaskScheduler（持久化调度器）**：
- 基于Quartz的企业级调度
- 支持集群部署和任务持久化
- 适合分布式环境
- 提供完整的任务调度功能

#### 1.2.7 高可用设计

系统通过多种机制确保高可用性：

**租约机制**：
- 任务获取时设置租约，防止重复调度
- 定期心跳更新，确保任务活跃
- 租约过期自动释放，重新调度

**故障恢复**：
- 自动检测过期租约
- 失败任务智能重试
- 系统重启后状态恢复

**监控告警**：
- 完整的指标监控
- 健康检查端点
- 异常情况自动告警

### 1.3 技术架构

#### 1.3.1 技术栈

- **后端框架**：Spring Boot 2.7.18
- **数据库**：H2（开发）/ PostgreSQL/MySQL（生产）
- **任务调度**：Spring @Scheduled + Quartz
- **HTTP客户端**：WebFlux、OkHttp、Apache HttpClient
- **监控**：Spring Boot Actuator + Micrometer + Prometheus
- **限流**：Resilience4j + 自定义实现

#### 1.3.2 核心特性

- **异步处理**: 支持WebFlux响应式编程
- **智能重试**: 多种退避策略，提高成功率
- **限流保护**: 多层次限流，防止系统过载
- **任务持久化**: 确保任务不丢失
- **监控完善**: 全面的指标和健康检查
- **配置灵活**: 支持多种部署模式

## 2. 技术架构与模块抽象

### 2.1 核心抽象接口

#### 2.1.1 调度器抽象
```java
public interface TaskScheduler {
    void start();
    void stop();
    boolean isRunning();
    String getType();
    boolean createAndSubmitTask(TaskDataEntity taskData, Integer maxRetryCount);
}
```

#### 2.1.2 HTTP执行器抽象
```java
public interface HttpExecutor {
    CompletableFuture<HttpResponseData> executeAsync(HttpRequestData request);
    HttpResponseData execute(HttpRequestData request);
    boolean isAsyncSupported();
    String getExecutorType();
}
```

#### 2.1.3 限流器抽象
```java
public interface AdvancedRateLimiter {
    boolean tryAcquire(String url);
    void release(String url);
    String getLimiterType();
}
```

#### 2.1.4 任务队列抽象
```java
public interface TaskQueue {
    boolean enqueue(String taskId);
    String tryDequeue();
    int size();
    int capacity();
}
```

### 2.2 模块实现架构

```
┌─────────────────────────────────────────────────────────────┐
│                    API Layer (Spring Web)                   │
├─────────────────────────────────────────────────────────────┤
│  TaskController → TaskService → TaskStateService           │
└─────────────────────┬───────────────────────────────────────┘
                      │
┌─────────────────────┴───────────────────────────────────────┐
│                Scheduler Abstraction Layer                  │
├─────────────────────────────────────────────────────────────┤
│  TaskScheduler Interface                                    │
│  ├── LocalTaskScheduler (内存队列 + 数据库扫描)              │
│  └── QuartzTaskScheduler (Quartz + 数据库持久化)            │
└─────────────────────┬───────────────────────────────────────┘
                      │
┌─────────────────────┴───────────────────────────────────────┐
│                Execution Abstraction Layer                  │
├─────────────────────────────────────────────────────────────┤
│  HttpExecutor Interface                                     │
│  ├── WebFluxExecutor (响应式异步)                           │
│  ├── OkHttpExecutor (同步阻塞)                              │
│  └── ApacheHttpExecutor (同步阻塞)                          │
└─────────────────────┬───────────────────────────────────────┘
                      │
┌─────────────────────┴───────────────────────────────────────┐
│                Rate Limiting Layer                          │
├─────────────────────────────────────────────────────────────┤
│  AdvancedRateLimiter Interface                              │
│  └── ResilienceRateLimiterImpl (Resilience4j + Semaphore)  │
└─────────────────────┬───────────────────────────────────────┘
                      │
┌─────────────────────┴───────────────────────────────────────┐
│                Persistence Layer (JPA)                      │
├─────────────────────────────────────────────────────────────┤
│  TaskEntity, TaskStateEntity, TaskDataEntity               │
│  TaskRepository, TaskStateRepository, TaskDataRepository   │
└─────────────────────────────────────────────────────────────┘
```

## 3. 核心模块实现细节

### 3.1 调度器实现对比

#### 3.1.1 LocalTaskScheduler实现
```java
@Component("localTaskScheduler")
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
public class LocalTaskScheduler implements TaskScheduler {
    
    @Scheduled(fixedDelay = 100)
    public void scanAndEnqueue() {
        // 扫描条件：status IN (PENDING, WAITING_RETRY) AND nextRunAt <= NOW
        var batch = taskStateRepository.findSchedulablePage(statuses, now, page);
        for (TaskStateEntity t : batch) {
            taskStateService.markScheduling(taskId, schedulingTtlMs);
            taskQueue.enqueue(taskId);
        }
    }
    
    @Scheduled(fixedDelay = 5000)
    public void releaseExpiredLeases() {
        // 清理过期租约：leaseExpiresAt <= NOW
        var expired = taskStateRepository.findWithExpiredLease(statuses, now);
        expired.forEach(t -> taskStateService.releaseExpiredLease(t.getTaskId()));
    }
}
```

#### 3.1.2 QuartzTaskScheduler实现
```java
@Component("quartzTaskScheduler")
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "quartz")
public class QuartzTaskScheduler implements TaskScheduler {
    
    @Override
    public boolean createAndSubmitTask(TaskDataEntity taskData, Integer maxRetryCount) {
        JobDetail jobDetail = JobBuilder.newJob(QuartzTaskJob.class)
            .withIdentity(taskData.getTaskId())
            .usingJobData("taskId", taskData.getTaskId())
            .build();
            
        Trigger trigger = TriggerBuilder.newTrigger()
            .withIdentity(taskData.getTaskId() + "_trigger")
            .startNow()
            .build();
            
        scheduler.scheduleJob(jobDetail, trigger);
        return true;
    }
}
```

### 3.2 HTTP执行器实现对比

#### 3.2.1 WebFluxExecutor（异步响应式）
```java
@Component
@ConditionalOnProperty(name = "http.executor", havingValue = "webflux")
public class WebFluxExecutor implements HttpExecutor {
    
    @Override
    public CompletableFuture<HttpResponseData> executeAsync(HttpRequestData request) {
        return webClient.method(HttpMethod.valueOf(request.getMethod()))
            .uri(request.getUrl())
            .headers(headers -> request.getHeaders().forEach(headers::add))
            .body(BodyInserters.fromValue(request.getBody()))
            .retrieve()
            .bodyToMono(String.class)
            .map(response -> new HttpResponseData(200, response, null))
            .onErrorResume(WebClientResponseException.class, ex -> 
                Mono.just(new HttpResponseData(ex.getRawStatusCode(), null, ex.getMessage())))
            .toFuture();
    }
    
    @Override
    public boolean isAsyncSupported() {
        return true;
    }
}
```

#### 3.2.2 OkHttpExecutor（同步阻塞）
```java
@Component
@ConditionalOnProperty(name = "http.executor", havingValue = "okhttp")
public class OkHttpExecutor implements HttpExecutor {
    
    @Override
    public HttpResponseData execute(HttpRequestData request) {
        Request okRequest = new Request.Builder()
            .url(request.getUrl())
            .method(request.getMethod(), 
                request.getBody() != null ? RequestBody.create(request.getBody(), MediaType.get("application/json")) : null)
            .build();
            
        try (Response response = httpClient.newCall(okRequest).execute()) {
            return new HttpResponseData(
                response.code(),
                response.body() != null ? response.body().string() : null,
                null
            );
        } catch (IOException e) {
            return new HttpResponseData(0, null, e.getMessage());
        }
    }
    
    @Override
    public boolean isAsyncSupported() {
        return false;
    }
}
```

### 3.3 限流器实现细节

#### 3.3.1 ResilienceRateLimiterImpl核心实现
```java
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

    @Override
    public boolean tryAcquire(String url) {
        String host = hostFromUrl(url);
        boolean ok = true;
        boolean concurrency = true;
        
        // 并发限流：基于Semaphore
        if (mode.contains("concurrency")) {
            Semaphore sem = hostToSemaphore.computeIfAbsent(host, h -> new Semaphore(perHostMax));
            concurrency = sem.tryAcquire();
            ok = concurrency && ok;
        }
        
        // 令牌桶限流：基于Resilience4j RateLimiter
        if (mode.contains("token") || mode.contains("window")) {
            ok = rateLimiterFor(host).acquirePermission() && ok;
        }
        
        // 失败时释放已获取的并发许可
        if (!ok && concurrency) {
            if (mode.contains("concurrency")) {
                Semaphore sem = hostToSemaphore.get(host);
                if (sem != null) sem.release();
            }
        }
        return ok;
    }
}
```

### 3.4 任务状态管理实现

#### 3.4.1 状态转换逻辑
```java
@Service("localTaskStateService")
public class LocalTaskStateService implements TaskStateService {
    
    @Transactional
    public TaskStateEntity markScheduling(String taskId, long ttlMs) {
        TaskStateEntity state = taskStateRepository.findByTaskId(taskId)
            .orElseThrow(() -> new TaskNotFoundException(taskId));
            
        if (!"PENDING".equals(state.getStatus()) && !"WAITING_RETRY".equals(state.getStatus())) {
            throw new IllegalStateException("Task " + taskId + " is not in schedulable state");
        }
        
        state.setStatus("SCHEDULING");
        state.setLeaseOwner(getInstanceId());
        state.setLeaseExpiresAt(OffsetDateTime.now().plusMillis(ttlMs));
        state.setUpdatedAt(OffsetDateTime.now());
        
        return taskStateRepository.save(state);
    }
    
    @Transactional
    public TaskStateEntity markRunning(String taskId, int leaseSeconds) {
        TaskStateEntity state = taskStateRepository.findByTaskId(taskId)
            .orElseThrow(() -> new TaskNotFoundException(taskId));
            
        if (!"SCHEDULING".equals(state.getStatus())) {
            throw new IllegalStateException("Task " + taskId + " is not in scheduling state");
        }
        
        state.setStatus("RUNNING");
        state.setLeaseExpiresAt(OffsetDateTime.now().plusSeconds(leaseSeconds));
        state.setHeartbeatAt(OffsetDateTime.now());
        state.setUpdatedAt(OffsetDateTime.now());
        
        return taskStateRepository.save(state);
    }
}
```

### 3.5 内存队列实现

#### 3.5.1 InMemoryTaskQueue核心实现
```java
@Component
public class InMemoryTaskQueue implements TaskQueue {
    private final Queue<String> queue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger size = new AtomicInteger(0);
    private final int capacity;
    private final MeterRegistry meterRegistry;
    
    public InMemoryTaskQueue(TaskProperties props, MeterRegistry meterRegistry) {
        this.capacity = props.getQueue().getCapacity();
        this.meterRegistry = meterRegistry;
        
        // 注册监控指标
        Gauge.builder("task.queue.size")
            .description("Current queue size")
            .register(meterRegistry, this, InMemoryTaskQueue::size);
    }
    
    @Override
    public boolean enqueue(String taskId) {
        if (size.get() >= capacity) {
            return false; // 队列满，触发背压
        }
        
        boolean added = queue.offer(taskId);
        if (added) {
            size.incrementAndGet();
            meterRegistry.counter("task.queue.enqueue").increment();
        }
        return added;
    }
    
    @Override
    public String tryDequeue() {
        String taskId = queue.poll();
        if (taskId != null) {
            size.decrementAndGet();
            meterRegistry.counter("task.queue.dequeue").increment();
        }
        return taskId;
    }
}
```

## 4. 配置与工厂模式实现

### 4.1 配置属性绑定

#### 4.1.1 TaskProperties配置类
```java
@ConfigurationProperties(prefix = "task")
@Component
public class TaskProperties {
    private Retry retry = new Retry();
    private Lease lease = new Lease();
    private Concurrency concurrency = new Concurrency();
    private Queue queue = new Queue();
    private RateLimit rateLimit = new RateLimit();
    private Scheduler scheduler = new Scheduler();
    
    public static class RateLimit {
        private String limiterMode = "concurrency";
        private int permitsPerSecond = 10;
        private int perHostMaxConcurrent = 4;
        private long limitedRetrySeconds = 1;
        
        // getters and setters
    }
    
    public static class Scheduler {
        private String type = "local";
        
        // getters and setters
    }
}
```

### 4.2 工厂模式实现

#### 4.2.1 HttpExecutorFactory
```java
@Component
public class HttpExecutorFactory {
    private final Map<String, HttpExecutor> executors;
    private final String configuredType;
    
    public HttpExecutorFactory(List<HttpExecutor> executorList, 
                              @Value("${http.executor}") String configuredType) {
        this.executors = executorList.stream()
            .collect(Collectors.toMap(HttpExecutor::getExecutorType, Function.identity()));
        this.configuredType = configuredType;
    }
    
    public HttpExecutor getExecutor() {
        return executors.get(configuredType);
    }
    
    public boolean isAsyncSupported() {
        return getExecutor().isAsyncSupported();
    }
    
    public String getExecutorType() {
        return configuredType;
    }
}
```

#### 4.2.2 条件Bean配置
```java
@Configuration
public class SchedulerConfig {
    
    @Bean
    @Primary
    @ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
    public TaskScheduler activeTaskSchedulerLocal(LocalTaskScheduler localTaskScheduler) {
        log.info("Using LocalTaskScheduler");
        return localTaskScheduler;
    }
    
    @Bean
    @Primary
    @ConditionalOnProperty(name = "task.scheduler.type", havingValue = "quartz")
    public TaskScheduler activeTaskSchedulerQuartz(QuartzTaskScheduler quartzTaskScheduler) {
        log.info("Using QuartzTaskScheduler with JDBC persistence");
        return quartzTaskScheduler;
    }
}
```

### 4.3 线程池配置

#### 4.3.1 ExecutorConfig
```java
@Configuration
public class ExecutorConfig {
    
    @Bean("taskWorkerPool")
    public ThreadPoolTaskExecutor taskWorkerPool(TaskProperties props) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(props.getConcurrency().getHttpWorkers() / 4);
        executor.setMaxPoolSize(props.getConcurrency().getHttpWorkers());
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("task-worker-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
    
    @Bean("callbackExecutorPool")
    public ThreadPoolTaskExecutor callbackExecutorPool(TaskProperties props) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(props.getConcurrency().getCallbackWorkers());
        executor.setMaxPoolSize(props.getConcurrency().getCallbackWorkers());
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("callback-");
        executor.initialize();
        return executor;
    }
}
```

## 5. 重试与退避算法实现

### 5.1 退避策略实现

#### 5.1.1 BackoffCalculator核心算法
```java
@Component
public class BackoffCalculator {
    
    public long calculateNextInterval(int attemptCount, RetryConfig config) {
        long baseInterval = config.getBaseIntervalMs();
        long maxInterval = config.getMaxIntervalMs();
        double jitterFactor = config.getJitterFactor();
        
        long interval;
        switch (config.getStrategy()) {
            case "fixed":
                interval = baseInterval;
                break;
            case "exponential":
                interval = Math.min(baseInterval * (1L << attemptCount), maxInterval);
                break;
            case "linear":
                interval = Math.min(baseInterval * (attemptCount + 1), maxInterval);
                break;
            default:
                interval = baseInterval;
        }
        
        // 添加抖动
        if (jitterFactor > 0) {
            double jitter = (Math.random() - 0.5) * 2 * jitterFactor;
            interval = (long) (interval * (1 + jitter));
        }
        
        return Math.max(interval, config.getMinRetrySeconds() * 1000);
    }
}
```



## 8. 系统配置详解

### 8.1 配置概览

系统提供了丰富的配置选项，支持从基础服务器配置到高级任务调度策略的全方位定制。所有配置项都支持通过`application.yml`文件进行设置，部分配置支持在任务提交时动态覆盖。

### 8.2 服务器与基础配置

#### 8.2.1 服务器配置
```yaml
server:
  port: 8080  # 服务器端口，默认8080
```
**作用**: 控制HTTP服务监听端口
**影响**: 
- 影响API访问地址（如：http://localhost:8080/api/tasks）
- 生产环境建议使用标准端口（80/443）或反向代理

#### 8.2.2 数据库配置
```yaml
spring:
  datasource:
    url: jdbc:h2:mem:rc;MODE=PostgreSQL;DB_CLOSE_DELAY=-1
    username: sa
    password: ""
  hikari:
    maximum-pool-size: 60      # 最大连接数
    minimum-idle: 20           # 最小空闲连接数
    connection-timeout: 30000  # 连接超时时间(毫秒)
    idle-timeout: 600000       # 空闲连接超时时间(毫秒)
    max-lifetime: 1800000      # 连接最大生命周期(毫秒)
```
**作用**: 控制数据库连接池行为
**影响**:
- `maximum-pool-size`: 影响系统最大并发数据库操作能力
- `minimum-idle`: 影响系统启动时的数据库连接预热
- 连接超时配置影响系统对数据库故障的响应时间

### 8.3 任务调度核心配置

#### 8.3.1 调度器类型配置
```yaml
task:
  scheduler:
    type: quartz  # 可选值：local|quartz
```
**作用**: 选择任务调度器实现
**影响**:
- `local`: 内存调度器，重启后任务丢失，适合开发测试
- `quartz`: 持久化调度器，支持集群，适合生产环境

#### 8.3.2 重试策略配置
```yaml
task:
  retry:
    maxRetryCount: 5           # 最大重试次数
    baseIntervalMs: 1000       # 基础重试间隔(毫秒)
    maxIntervalMs: 30000       # 最大重试间隔(毫秒)
    jitterFactor: 0.5          # 抖动因子
    strategy: exponential      # 退避策略：fixed|exponential|linear
    minRetrySeconds: 1         # 最小重试间隔(秒)
```
**作用**: 控制任务失败时的重试行为
**影响**:
- `maxRetryCount`: 影响任务最终成功率，过高会增加系统负载
- `strategy`: 影响重试间隔增长模式
  - `exponential`: 指数退避，适合处理临时故障
  - `fixed`: 固定间隔，适合处理持续性问题
  - `linear`: 线性增长，平衡处理各种情况
- `jitterFactor`: 添加随机性，避免重试风暴

#### 8.3.3 并发控制配置
```yaml
task:
  concurrency:
    httpWorkers: 4            # HTTP工作线程数
    callbackWorkers: 2        # 回调工作线程数
    maxConcurrentRequests: 100 # 最大并发HTTP请求数
    connectionPoolSize: 200   # HTTP连接池大小
```
**作用**: 控制任务执行的并发度
**影响**:
- `httpWorkers`: 影响系统处理HTTP任务的线程池大小
- `callbackWorkers`: 影响回调任务的处理能力
- `maxConcurrentRequests`: 控制同时执行的HTTP请求数量，防止资源耗尽
- `connectionPoolSize`: 控制HTTP连接池大小，影响网络连接复用
- 过高会导致资源竞争，过低会影响性能

#### 8.3.4 限流配置
```yaml
task:
  rateLimit:
    limiterMode: none         # 限流模式：none|concurrency|token|concurrency+token
    permitsPerSecond: 100     # 每秒允许的请求数
    perHostMaxConcurrent: 100 # 每个主机的最大并发请求数
    limitedRetrySeconds: 1    # 限流后的重试间隔(秒)
```
**作用**: 控制对目标服务的请求频率
**影响**:
- `limiterMode`: 
  - `none`: 不限流，适合内部服务
  - `concurrency`: 并发限流，保护目标服务
  - `token`: 令牌桶限流，控制请求速率
  - `concurrency+token`: 双重限流，最严格保护
- `perHostMaxConcurrent`: 防止对单个目标服务造成过大压力

### 8.4 队列与存储配置

#### 8.4.1 内存队列配置
```yaml
task:
  queue:
    capacity: 1000            # LocalTask调度器内存队列容量
  scan:
    pageSize: 100             # 扫库循环分页大小
```
**作用**: 控制内存队列和数据库扫描行为
**影响**:
- `capacity`: 影响系统能缓存的任务数量，过高占用内存
- `pageSize`: 影响数据库查询效率，过大增加内存使用

#### 8.4.2 租约配置
```yaml
task:
  lease:
    ttlMs: 60000              # 租约生存时间(毫秒)
    heartbeatMs: 10000        # 心跳间隔(毫秒)
    schedulingTtlMs: 120000   # 调度租约生存时间(毫秒)
  execution:
    leaseSeconds: 300         # 执行租约时间(秒)
```
**作用**: 控制任务租约和心跳机制
**影响**:
- `ttlMs`: 影响任务故障检测速度，过短增加误判
- `heartbeatMs`: 影响心跳频率，过频增加系统负载
- `leaseSeconds`: 影响任务执行超时检测

### 8.5 HTTP执行器配置

#### 8.5.1 执行器类型配置
```yaml
http:
  executor: webflux  # 可选值：webflux|webclient|okhttp|apache
```
**作用**: 选择HTTP客户端实现
**影响**:
- `webflux`: 响应式客户端，支持异步，性能最佳
- `webclient`: 同步WebClient，兼容性好
- `okhttp`: 高性能HTTP客户端，功能丰富
- `apache`: 传统HTTP客户端，稳定可靠


## 9. 关键技术实现

### 8.1 异步执行支持

#### 8.1.1 异步任务执行器
```java
@Component
public class AsyncTaskExecutor {
    
    @Async("taskWorkerPool")
    public CompletableFuture<AsyncTaskResult> executeTaskAsync(
            TaskDataEntity taskData, TaskJob taskJob, 
            TaskStateService stateService, Map<String, Object> context) {
        
        return CompletableFuture.supplyAsync(() -> {
            try {
                // 执行任务逻辑
                TaskResult result = taskJob.execute(taskData, context);
                return new AsyncTaskResult(true, result, null);
            } catch (Exception e) {
                return new AsyncTaskResult(false, null, e);
            }
        }).thenApplyAsync(result -> {
            // 在回调线程池中处理结果
            if (result.isSuccess()) {
                stateService.markSucceeded(taskData.getTaskId(), result.getData());
            } else {
                handleFailure(taskData, result.getError(), stateService);
            }
            return result;
        }, callbackExecutor);
    }
}
```

### 8.2 背压处理机制

#### 8.2.1 队列满处理策略
```java
public class BackpressureHandler {
    
    public boolean handleQueueFull(String taskId, TaskQueue queue, TaskStateService stateService) {
        // 1. 尝试本地重入队
        if (queue.enqueue(taskId)) {
            return true;
        }
        
        // 2. 队列满，延迟重试
        long backoffSeconds = taskProperties.getDelay().getQueueFullBackoffSeconds();
        stateService.markWaitingRetry(taskId, backoffSeconds, "Queue full", null);
        return false;
    }
    
    public boolean handleThreadPoolSaturated(String taskId, TaskQueue queue) {
        // 线程池饱和，优先本地重入队
        if (queue.enqueue(taskId)) {
            // 短暂休眠避免忙循环
            try {
                Thread.sleep(taskProperties.getDelay().getExecutorSaturatedBackoffMs());
            } catch (InterruptedException ignored) {}
            return true;
        }
        return false;
    }
}
```

### 8.3 租约管理实现

#### 8.3.1 租约获取与释放
```java
@Service
public class LeaseManager {
    
    public boolean acquireLease(String taskId, long ttlMs) {
        String instanceId = getInstanceId();
        OffsetDateTime expiresAt = OffsetDateTime.now().plusMillis(ttlMs);
        
        // 使用乐观锁更新租约
        int updated = taskStateRepository.updateLease(taskId, instanceId, expiresAt);
        return updated > 0;
    }
    
    public void releaseLease(String taskId) {
        taskStateRepository.clearLease(taskId);
    }
    
    public void extendLease(String taskId, long ttlMs) {
        OffsetDateTime newExpiresAt = OffsetDateTime.now().plusMillis(ttlMs);
        taskStateRepository.updateLeaseExpiry(taskId, newExpiresAt);
    }
    
    @Scheduled(fixedDelay = 5000)
    public void cleanupExpiredLeases() {
        List<TaskStateEntity> expired = taskStateRepository.findWithExpiredLease(
            List.of("SCHEDULING", "RUNNING"), OffsetDateTime.now()
        );
        
        expired.forEach(task -> {
            log.info("Releasing expired lease for task: {}", task.getTaskId());
            releaseLease(task.getTaskId());
            // 重置状态为PENDING，等待重新调度
            taskStateRepository.updateStatus(task.getTaskId(), "PENDING");
        });
    }
}
```


## 9. 快速开发指南

### 9.1 核心架构

#### 9.1.1 系统分层
```
API层 → 服务层 → 调度层 → 执行层 → 存储层
```

- **API层**：REST接口，处理HTTP请求
- **服务层**：业务逻辑，任务管理
- **调度层**：任务调度，支持Local/Quartz两种模式
- **执行层**：HTTP请求执行，支持多种客户端
- **存储层**：数据持久化，H2数据库

#### 9.1.2 关键组件
- **TaskScheduler**：任务调度器接口
- **HttpExecutor**：HTTP执行器接口
- **AdvancedRateLimiter**：限流器接口
- **TaskQueue**：任务队列接口

### 9.2 开发环境搭建

#### 9.2.1 快速启动
```bash
# 1. 克隆项目
git clone <项目地址>

# 2. 启动应用
mvn spring-boot:run

# 3. 访问API
curl -X POST http://localhost:8080/tasks \
  -H "Content-Type: application/json" \
  -d '{"url": "https://httpbin.org/post", "method": "POST"}'
```

#### 9.2.2 配置说明
```yaml
# 选择调度器类型
task:
  scheduler:
    type: local  # local 或 quartz

# 选择HTTP执行器
http:
  executor: webflux  # webflux, okhttp, apache

# 限流配置
task:
  rateLimit:
    limiterMode: none  # none, concurrency, token, concurrency+token
```

### 9.3 核心功能开发

#### 9.3.1 添加新的HTTP执行器
1. 实现`HttpExecutor`接口
2. 添加`@Component`注解
3. 在配置中指定使用

#### 9.3.2 添加新的调度器
1. 实现`TaskScheduler`接口
2. 添加`@ConditionalOnProperty`注解
3. 在`SchedulerConfig`中配置Bean

#### 9.3.3 添加新的限流策略
1. 实现`AdvancedRateLimiter`接口
2. 添加`@Component`注解
3. 在配置中指定使用

### 9.4 任务生命周期

#### 9.4.1 任务状态流转
```
PENDING → SCHEDULING → RUNNING → SUCCEEDED/FAILED
    ↓           ↓
WAITING_RETRY ← CANCELLED
```

#### 9.4.2 关键状态说明
- **PENDING**：等待调度
- **SCHEDULING**：正在调度
- **RUNNING**：正在执行
- **SUCCEEDED**：执行成功
- **FAILED**：执行失败
- **WAITING_RETRY**：等待重试
- **CANCELLED**：已取消

### 9.5 监控与调试

#### 9.5.1 监控端点
- **健康检查**：`/actuator/health`
- **应用信息**：`/actuator/info`
- **性能指标**：`/actuator/metrics`
- **Prometheus**：`/actuator/prometheus`

#### 9.5.2 数据库控制台
- **H2控制台**：`http://localhost:8080/h2-console`
- **JDBC URL**：`jdbc:h2:mem:rc`
- **用户名**：`sa`
- **密码**：空


