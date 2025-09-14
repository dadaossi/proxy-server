package com.experimental.proxy.scheduler;

import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.AsyncTaskResult;
import com.experimental.proxy.scheduler.core.TaskResult;
import com.experimental.proxy.scheduler.core.executor.CommonTaskExecutor;
import com.experimental.proxy.scheduler.handler.HttpTaskHandler;
import com.experimental.proxy.scheduler.local.LocalSchedulerTaskJob;
import com.experimental.proxy.scheduler.core.TaskStateService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 同步回退线程测试
 * 验证当异步执行不可用时，回退到同步执行不会创建额外的异步线程
 */
@SpringBootTest
@TestPropertySource(properties = {
    "http.executor=okhttp",  // 使用OkHttp，不支持异步执行
    "task.scheduler.type=local",
    "task.concurrency.httpWorkers=10",
    "task.concurrency.callbackWorkers=5"
})
public class SyncFallbackThreadTest {
    
    @Autowired
    private HttpExecutorFactory executorFactory;
    
    @Autowired
    private CommonTaskExecutor commonTaskExecutor;
    
    @Autowired
    private HttpTaskHandler httpTaskHandler;
    
    @Autowired
    private LocalSchedulerTaskJob localTaskJob;
    
    @Autowired
    private TaskStateService taskStateService;
    
    @Autowired
    @Qualifier("callbackExecutorPool")
    private ThreadPoolTaskExecutor callbackExecutor;
    
    @Test
    public void testSyncFallbackExecution() throws InterruptedException {
        // 验证HTTP执行器不支持异步
        assertFalse(executorFactory.isAsyncSupported());
        assertFalse(httpTaskHandler.isAsyncSupported());
        
        // 创建测试任务数据
        TaskDataEntity taskData = createTestTaskData();
        
        // 记录执行线程
        AtomicReference<String> executionThreadName = new AtomicReference<>();
        AtomicReference<String> callbackThreadName = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        
        // 构建调度器上下文
        Map<String, Object> schedulerContext = new HashMap<>();
        
        // 异步执行任务（会回退到同步执行）
        AsyncTaskResult asyncResult = commonTaskExecutor.executeTaskAsync(
            taskData, localTaskJob, taskStateService, schedulerContext);
        
        // 添加完成回调
        asyncResult.onComplete(result -> {
            callbackThreadName.set(Thread.currentThread().getName());
            latch.countDown();
        });
        
        // 等待任务完成
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        
        // 验证回调在回调线程池中执行
        assertNotNull(callbackThreadName.get());
        assertTrue(callbackThreadName.get().contains("cb-worker"), 
                   "Callback should execute in callback thread pool, but was: " + callbackThreadName.get());
    }
    
    @Test
    public void testHttpExecutorFactoryWithOkHttp() {
        // 验证OkHttp配置下不支持异步
        assertNotNull(executorFactory);
        assertFalse(executorFactory.isAsyncSupported());
        assertTrue(executorFactory.getExecutorType().contains("OKHTTP"));
        
        // 验证HTTP任务处理器不支持异步
        assertNotNull(httpTaskHandler);
        assertFalse(httpTaskHandler.isAsyncSupported());
    }
    
    @Test
    public void testThreadPoolConfiguration() {
        // 验证线程池配置
        assertNotNull(callbackExecutor);
        assertEquals(5, callbackExecutor.getCorePoolSize());
        assertEquals(5, callbackExecutor.getMaxPoolSize());
        assertTrue(callbackExecutor.getThreadNamePrefix().contains("cb-worker"));
    }
    
    private TaskDataEntity createTestTaskData() {
        TaskDataEntity taskData = new TaskDataEntity();
        taskData.setTaskId("test-sync-task-" + System.currentTimeMillis());
        taskData.setTenantId("test-tenant");
        taskData.setType("NORMAL");
        taskData.setRequestData("{\"method\":\"GET\",\"url\":\"https://httpbin.org/get\"}");
        taskData.setBackoffStrategy("exponential");
        taskData.setBackoffBaseMs(1000L);
        taskData.setBackoffMaxMs(30000L);
        taskData.setBackoffJitter(0.0);
        return taskData;
    }
}
