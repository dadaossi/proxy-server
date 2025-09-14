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
 * Local调度器按需加载测试
 * 验证当task.scheduler.type=local时，只加载LocalTaskScheduler
 */
@SpringBootTest
@TestPropertySource(properties = {
    "task.scheduler.type=local",
    "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration"
})
public class LocalSchedulerLoadingTest {
    
    @Autowired
    private ApplicationContext context;
    
    @Test
    public void testLocalSchedulerLoaded() {
        // 验证LocalTaskScheduler被加载
        LocalTaskScheduler localScheduler = context.getBean(LocalTaskScheduler.class);
        assertNotNull(localScheduler);
        System.out.println("✅ LocalTaskScheduler loaded: " + localScheduler.getClass().getSimpleName());
        
        // 验证QuartzTaskScheduler未被加载
        assertThrows(NoSuchBeanDefinitionException.class, () -> {
            context.getBean(QuartzTaskScheduler.class);
        });
        System.out.println("✅ QuartzTaskScheduler not loaded (as expected)");
        
        // 验证Quartz Scheduler未被加载
        assertThrows(NoSuchBeanDefinitionException.class, () -> {
            context.getBean(Scheduler.class);
        });
        System.out.println("✅ Quartz Scheduler not loaded (as expected)");
        
        // 验证活跃调度器是LocalTaskScheduler
        TaskScheduler activeScheduler = context.getBean(TaskScheduler.class);
        assertNotNull(activeScheduler);
        assertEquals("local", activeScheduler.getType());
        System.out.println("✅ Active scheduler type: " + activeScheduler.getType());
    }
}
