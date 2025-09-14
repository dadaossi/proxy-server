package com.experimental.proxy.scheduler.config;

import com.experimental.proxy.scheduler.core.TaskScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 调度器启动器
 * 在应用启动完成后自动启动调度器
 */
@Component
public class SchedulerStarter {
    private static final Logger log = LoggerFactory.getLogger(SchedulerStarter.class);
    
    private final TaskScheduler activeTaskScheduler;

    public SchedulerStarter(TaskScheduler activeTaskScheduler) {
        this.activeTaskScheduler = activeTaskScheduler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startScheduler() {
        try {
            activeTaskScheduler.start();
            log.info("Task scheduler started successfully, type: {}", activeTaskScheduler.getType());
        } catch (Exception e) {
            log.error("Failed to start task scheduler", e);
        }
    }
}
