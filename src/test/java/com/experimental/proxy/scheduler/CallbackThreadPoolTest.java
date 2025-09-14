package com.experimental.proxy.scheduler;

import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.scheduler.core.AsyncTaskResult;
import com.experimental.proxy.scheduler.core.TaskResult;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 回调线程池测试
 * 验证异步回调在正确的线程池中执行，避免阻塞IO线程
 */
@SpringBootTest
@TestPropertySource(properties = {
    "http.executor=webflux",
    "task.scheduler.type=local",
    "task.concurrency.httpWorkers=10",
    "task.concurrency.callbackWorkers=5"
})
public class CallbackThreadPoolTest {
    
    @Autowired
    private HttpExecutorFactory executorFactory;
    
    @Autowired
    @Qualifier("callbackExecutorPool")
    private ThreadPoolTaskExecutor callbackExecutor;
    
    @Test
    public void testCallbackThreadPool() throws InterruptedException {
        // 验证回调线程池配置
        assertNotNull(callbackExecutor);
        assertEquals(5, callbackExecutor.getCorePoolSize());
        assertEquals(5, callbackExecutor.getMaxPoolSize());
        assertTrue(callbackExecutor.getThreadNamePrefix().contains("cb-worker"));
    }
    
    @Test
    public void testAsyncCallbackExecution() throws InterruptedException {
        // 创建异步任务结果
        CompletableFuture<TaskResult> future = CompletableFuture.completedFuture(TaskResult.success("test"));
        AsyncTaskResult asyncResult = new AsyncTaskResult("test-task", future, callbackExecutor);
        
        // 记录回调执行线程
        AtomicReference<String> callbackThreadName = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        
        // 添加回调
        asyncResult.onComplete(result -> {
            callbackThreadName.set(Thread.currentThread().getName());
            latch.countDown();
        });
        
        // 等待回调执行
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        
        // 验证回调在回调线程池中执行
        assertNotNull(callbackThreadName.get());
        assertTrue(callbackThreadName.get().contains("cb-worker"));
    }
    
    @Test
    public void testAsyncCallbackWithoutThreadPool() throws InterruptedException {
        // 创建异步任务结果（不指定回调线程池）
        CompletableFuture<TaskResult> future = CompletableFuture.completedFuture(TaskResult.success("test"));
        AsyncTaskResult asyncResult = new AsyncTaskResult("test-task", future);
        
        // 记录回调执行线程
        AtomicReference<String> callbackThreadName = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        
        // 添加回调
        asyncResult.onComplete(result -> {
            callbackThreadName.set(Thread.currentThread().getName());
            latch.countDown();
        });
        
        // 等待回调执行
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        
        // 验证回调在当前线程中执行（没有指定线程池）
        assertNotNull(callbackThreadName.get());
        // 由于没有指定线程池，回调会在CompletableFuture的默认线程中执行
    }
    
    @Test
    public void testHttpExecutorFactory() {
        // 验证HTTP执行器工厂
        assertNotNull(executorFactory);
        assertTrue(executorFactory.isAsyncSupported());
        assertEquals("WebFlux", executorFactory.getExecutorType());
    }
}
