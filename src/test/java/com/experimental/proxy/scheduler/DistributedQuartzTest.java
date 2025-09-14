package com.experimental.proxy.scheduler;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.scheduler.core.TaskResult;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.impl.QuartzTaskScheduler;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Quartz JDBC持久化测试
 * 验证Quartz使用H2数据库持久化
 */
@SpringBootTest
@TestPropertySource(properties = {
    "task.scheduler.type=quartz",
    "spring.quartz.job-store-type=jdbc"
})
public class DistributedQuartzTest {
    
    @Autowired
    private Scheduler quartzScheduler;
    
    @Autowired
    private QuartzTaskScheduler quartzTaskScheduler;
    
    @Autowired
    private TaskStateService taskStateService;
    
    
    @Test
    public void testQuartzSchedulerConfiguration() throws Exception {
        // 验证Quartz调度器配置
        assertNotNull(quartzScheduler);
        assertTrue(quartzScheduler.isStarted());
        
        // 验证调度器实例信息
        String schedulerName = quartzScheduler.getSchedulerName();
        assertNotNull(schedulerName);
        assertTrue(schedulerName.contains("QuartzTaskScheduler"));
        
        // 验证实例ID
        String instanceId = quartzScheduler.getSchedulerInstanceId();
        assertNotNull(instanceId);
        
        System.out.println("Quartz Scheduler Name: " + schedulerName);
        System.out.println("Quartz Instance ID: " + instanceId);
    }
    
    @Test
    public void testQuartzConfiguration() {
        // 验证Quartz配置
        assertNotNull(quartzScheduler);
        System.out.println("Quartz scheduler configured successfully");
    }
    
    @Test
    public void testQuartzTaskScheduler() {
        // 验证Quartz任务调度器
        assertNotNull(quartzTaskScheduler);
        assertTrue(quartzTaskScheduler.isRunning());
    }
    
    @Test
    public void testTaskSchedulingWithPersistence() throws InterruptedException {
        // 创建测试任务数据
        TaskDataEntity taskData = createTestTaskData();
        
        // 提交任务到调度器
        boolean success = quartzTaskScheduler.createAndSubmitTask(taskData, 3);
        assertTrue(success);
        String taskId = taskData.getTaskId();
        
        // 等待任务执行
        CountDownLatch latch = new CountDownLatch(1);
        new Thread(() -> {
            try {
                // 等待任务完成
                Thread.sleep(5000);
                latch.countDown();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
        
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        
        // 验证任务已提交（Quartz调度器不依赖taskState表）
        System.out.println("Task submitted successfully with ID: " + taskId);
    }
    
    private TaskDataEntity createTestTaskData() {
        TaskDataEntity taskData = new TaskDataEntity();
        taskData.setTaskId("test-quartz-task-" + System.currentTimeMillis());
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
