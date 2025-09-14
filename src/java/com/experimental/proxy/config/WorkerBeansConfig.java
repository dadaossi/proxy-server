package com.experimental.proxy.config;

import com.experimental.proxy.core.limit.AdvancedRateLimiter;
import com.experimental.proxy.core.limit.ResilienceRateLimiterImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WorkerBeansConfig {
    @Bean
    public AdvancedRateLimiter advancedRateLimiter(TaskProperties props) {
        return new ResilienceRateLimiterImpl(props);
    }
}


