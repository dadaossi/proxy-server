package com.experimental.proxy.scheduler;

import com.experimental.proxy.scheduler.core.TaskScheduler;
import com.experimental.proxy.scheduler.impl.LocalTaskScheduler;
import com.experimental.proxy.scheduler.impl.QuartzTaskScheduler;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Quartz调度器按需加载测试
 * 验证当task.scheduler.type=quartz时，只加载QuartzTaskScheduler
 */
@SpringBootTest
@TestPropertySource(properties = {
    "task.scheduler.type=quartz",
    "spring.quartz.job-store-type=jdbc"
})
public class QuartzSchedulerLoadingTest {
    
    @Autowired
    private ApplicationContext context;
    
    @Test
    public void testQuartzSchedulerLoaded() {
        // 验证QuartzTaskScheduler被加载
        QuartzTaskScheduler quartzScheduler = context.getBean(QuartzTaskScheduler.class);
        assertNotNull(quartzScheduler);
        System.out.println("✅ QuartzTaskScheduler loaded: " + quartzScheduler.getClass().getSimpleName());
        
        // 验证Quartz Scheduler被加载
        Scheduler scheduler = context.getBean(Scheduler.class);
        assertNotNull(scheduler);
        System.out.println("✅ Quartz Scheduler loaded: " + scheduler.getClass().getSimpleName());
        
        // 验证LocalTaskScheduler未被加载
        assertThrows(NoSuchBeanDefinitionException.class, () -> {
            context.getBean(LocalTaskScheduler.class);
        });
        System.out.println("✅ LocalTaskScheduler not loaded (as expected)");
        
        // 验证活跃调度器是QuartzTaskScheduler
        TaskScheduler activeScheduler = context.getBean(TaskScheduler.class);
        assertNotNull(activeScheduler);
        assertEquals("quartz", activeScheduler.getType());
        System.out.println("✅ Active scheduler type: " + activeScheduler.getType());
    }
}
