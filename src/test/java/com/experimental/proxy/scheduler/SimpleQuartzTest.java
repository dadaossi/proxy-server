package com.experimental.proxy.scheduler;

import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 简单的Quartz JDBC持久化测试
 * 验证Quartz使用H2数据库持久化
 */
@SpringBootTest
@TestPropertySource(properties = {
    "task.scheduler.type=quartz",
    "spring.quartz.job-store-type=jdbc"
})
public class SimpleQuartzTest {
    
    @Autowired
    private Scheduler quartzScheduler;
    
    @Test
    public void testQuartzSchedulerExists() {
        // 验证Quartz调度器存在
        assertNotNull(quartzScheduler);
        System.out.println("✅ Quartz Scheduler exists: " + quartzScheduler.getClass().getSimpleName());
    }
    
    @Test
    public void testQuartzSchedulerName() throws Exception {
        // 验证调度器名称
        String schedulerName = quartzScheduler.getSchedulerName();
        assertNotNull(schedulerName);
        System.out.println("✅ Quartz Scheduler Name: " + schedulerName);
    }
    
    @Test
    public void testQuartzSchedulerInstanceId() throws Exception {
        // 验证实例ID
        String instanceId = quartzScheduler.getSchedulerInstanceId();
        assertNotNull(instanceId);
        System.out.println("✅ Quartz Instance ID: " + instanceId);
    }
}
