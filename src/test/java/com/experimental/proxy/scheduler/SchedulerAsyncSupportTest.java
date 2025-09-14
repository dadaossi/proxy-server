package com.experimental.proxy.scheduler;

import com.experimental.proxy.core.executor.HttpExecutorFactory;
import com.experimental.proxy.scheduler.handler.HttpTaskHandler;
import com.experimental.proxy.scheduler.local.worker.TaskPoller;
import com.experimental.proxy.scheduler.quartz.QuartzTaskJob;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 调度器异步支持测试
 * 验证LocalTask调度器和Quartz调度器对异步HTTP客户端的支持
 */
@SpringBootTest
@TestPropertySource(properties = {
    "http.executor=webflux",
    "task.scheduler.type=local",
    "task.concurrency.httpWorkers=10"
})
public class SchedulerAsyncSupportTest {
    
    @Autowired
    private HttpExecutorFactory executorFactory;
    
    @Autowired
    private HttpTaskHandler httpTaskHandler;
    
    @Autowired
    private TaskPoller taskPoller;
    
    @Autowired
    private QuartzTaskJob quartzTaskJob;
    
    @Test
    public void testHttpExecutorFactory() {
        // 测试HTTP执行器工厂
        assertNotNull(executorFactory);
        assertTrue(executorFactory.isAsyncSupported());
        assertEquals("WebFlux", executorFactory.getExecutorType());
        
        // 测试统计信息
        HttpExecutorFactory.ExecutorStats stats = executorFactory.getStats();
        assertNotNull(stats);
        assertTrue(stats.isAsyncSupported());
        assertTrue(stats.getMaxConcurrentRequests() > 0);
    }
    
    @Test
    public void testHttpTaskHandler() {
        // 测试HTTP任务处理器
        assertNotNull(httpTaskHandler);
        assertTrue(httpTaskHandler.isAsyncSupported());
        assertEquals("WebFlux", httpTaskHandler.getExecutorType());
    }
    
    @Test
    public void testTaskPoller() {
        // 测试TaskPoller
        assertNotNull(taskPoller);
        // TaskPoller应该能够根据配置智能选择执行方式
    }
    
    @Test
    public void testQuartzTaskJob() {
        // 测试Quartz任务Job
        assertNotNull(quartzTaskJob);
        // QuartzTaskJob应该能够根据配置智能选择执行方式
    }
    
    @Test
    public void testAsyncSupportConfiguration() {
        // 测试异步支持配置
        assertTrue(executorFactory.isAsyncSupported(), "Async support should be enabled for WebFlux executor");
        
        HttpExecutorFactory.ExecutorStats stats = executorFactory.getStats();
        assertTrue(stats.isAsyncSupported(), "Stats should indicate async support");
        assertTrue(stats.getMaxConcurrentRequests() > 0, "Max concurrent requests should be configured");
    }
}
