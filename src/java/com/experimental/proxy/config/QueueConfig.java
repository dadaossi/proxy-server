package com.experimental.proxy.config;

import com.experimental.proxy.scheduler.local.queue.TaskQueue;
import com.experimental.proxy.scheduler.local.queue.InMemoryTaskQueue;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.micrometer.core.instrument.MeterRegistry;

@Configuration
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
public class QueueConfig {
    @Bean
    public TaskQueue taskQueue(TaskProperties props, MeterRegistry meterRegistry) {
        return new InMemoryTaskQueue(props, meterRegistry);
    }
}


