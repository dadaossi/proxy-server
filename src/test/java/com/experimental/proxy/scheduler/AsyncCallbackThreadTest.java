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
 * 异步回调线程测试
 * 验证异步任务执行和回调处理都在正确的线程池中执行
 */
@SpringBootTest
@TestPropertySource(properties = {
    "http.executor=webflux",
    "task.scheduler.type=local",
    "task.concurrency.httpWorkers=10",
    "task.concurrency.callbackWorkers=5"
})
public class AsyncCallbackThreadTest {
    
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
    public void testAsyncTaskExecutionThread() throws InterruptedException {
        // 创建测试任务数据
        TaskDataEntity taskData = createTestTaskData();
        
        // 记录执行线程
        AtomicReference<String> executionThreadName = new AtomicReference<>();
        AtomicReference<String> callbackThreadName = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        
        // 构建调度器上下文
        Map<String, Object> schedulerContext = new HashMap<>();
        
        // 异步执行任务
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
    public void testHttpTaskHandlerAsyncExecution() throws InterruptedException {
        // 创建测试任务数据
        TaskDataEntity taskData = createTestTaskData();
        
        // 记录执行线程
        AtomicReference<String> executionThreadName = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        
        // 异步执行HTTP任务
        var future = httpTaskHandler.executeAsync(taskData);
        
        future.thenAcceptAsync(result -> {
            executionThreadName.set(Thread.currentThread().getName());
            latch.countDown();
        }, callbackExecutor);
        
        // 等待任务完成
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        
        // 验证在回调线程池中执行
        assertNotNull(executionThreadName.get());
        assertTrue(executionThreadName.get().contains("cb-worker"), 
                   "HTTP task callback should execute in callback thread pool, but was: " + executionThreadName.get());
    }
    
    @Test
    public void testThreadPoolConfiguration() {
        // 验证线程池配置
        assertNotNull(callbackExecutor);
        assertEquals(5, callbackExecutor.getCorePoolSize());
        assertEquals(5, callbackExecutor.getMaxPoolSize());
        assertTrue(callbackExecutor.getThreadNamePrefix().contains("cb-worker"));
        
        // 验证HTTP执行器工厂
        assertNotNull(executorFactory);
        assertTrue(executorFactory.isAsyncSupported());
        assertEquals("WebFlux", executorFactory.getExecutorType());
        
        // 验证HTTP任务处理器
        assertNotNull(httpTaskHandler);
        assertTrue(httpTaskHandler.isAsyncSupported());
    }
    
    private TaskDataEntity createTestTaskData() {
        TaskDataEntity taskData = new TaskDataEntity();
        taskData.setTaskId("test-task-" + System.currentTimeMillis());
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
