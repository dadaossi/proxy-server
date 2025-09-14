package com.experimental.proxy.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class ExecutorConfig {
    @Bean(name = "taskWorkerPool")
    public ThreadPoolTaskExecutor taskWorkerPool(TaskProperties props) {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("task-worker-");
        ex.setCorePoolSize(props.getConcurrency().getHttpWorkers());
        ex.setMaxPoolSize(props.getConcurrency().getHttpWorkers());
        ex.setQueueCapacity(1000);
        ex.initialize();
        return ex;
    }
    @Bean(name = "httpExecutorPool")
    public ThreadPoolTaskExecutor httpExecutorPool(TaskProperties props) {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("http-worker-");
        ex.setCorePoolSize(props.getConcurrency().getHttpWorkers());
        ex.setMaxPoolSize(props.getConcurrency().getHttpWorkers());
        ex.setQueueCapacity(1000);
        ex.initialize();
        return ex;
    }

    @Bean(name = "callbackExecutorPool")
    public ThreadPoolTaskExecutor callbackExecutorPool(TaskProperties props) {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("cb-worker-");
        ex.setCorePoolSize(props.getConcurrency().getCallbackWorkers());
        ex.setMaxPoolSize(props.getConcurrency().getCallbackWorkers());
        ex.setQueueCapacity(1000);
        ex.initialize();
        return ex;
    }
}


