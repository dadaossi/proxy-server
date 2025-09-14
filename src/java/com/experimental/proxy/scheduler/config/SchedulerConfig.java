package com.experimental.proxy.scheduler.config;

import com.experimental.proxy.core.persistence.repository.TaskStateRepository;
import com.experimental.proxy.scheduler.core.TaskScheduler;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.impl.LocalTaskScheduler;
import com.experimental.proxy.core.service.LocalTaskStateService;
import com.experimental.proxy.scheduler.impl.QuartzTaskScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

/**
 * 调度器配置类
 * 根据配置选择具体的调度器实现
 */
@Configuration
public class SchedulerConfig {
    private static final Logger log = LoggerFactory.getLogger(SchedulerConfig.class);
    
    @Value("${task.scheduler.type:local}")
    private String schedulerType;
    
    private TaskScheduler activeScheduler;

    /**
     * 创建任务状态服务
     */
    @Bean
    @Primary
    public TaskStateService taskStateService(TaskStateRepository taskStateRepository,
                                           com.experimental.proxy.core.persistence.repository.TaskDataRepository taskDataRepository,
                                           com.experimental.proxy.util.InstanceId instanceId) {
        return new LocalTaskStateService(taskStateRepository, taskDataRepository, instanceId);
    }

    // Quartz调度器由Spring Boot自动配置，无需手动定义

    // 调度器Bean已通过@Component注解自动创建，无需手动定义

    /**
     * 根据配置选择活跃的调度器 - Local调度器
     */
    @Bean
    @Primary
    @ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
    public TaskScheduler activeTaskSchedulerLocal(LocalTaskScheduler localTaskScheduler) {
        log.info("Using LocalTaskScheduler");
        return localTaskScheduler;
    }

    /**
     * 根据配置选择活跃的调度器 - Quartz调度器
     */
    @Bean
    @Primary
    @ConditionalOnProperty(name = "task.scheduler.type", havingValue = "quartz")
    public TaskScheduler activeTaskSchedulerQuartz(QuartzTaskScheduler quartzTaskScheduler) {
        log.info("Using QuartzTaskScheduler with JDBC persistence");
        return quartzTaskScheduler;
    }

    @PostConstruct
    public void startScheduler() {
        // 调度器将在应用启动时自动启动
        log.info("Scheduler configuration initialized with type: {}", schedulerType);
    }

    @PreDestroy
    public void stopScheduler() {
        if (activeScheduler != null && activeScheduler.isRunning()) {
            activeScheduler.stop();
        }
    }
}
