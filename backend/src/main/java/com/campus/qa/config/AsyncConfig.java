package com.campus.qa.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class AsyncConfig {

    public static final String INDEX_EXECUTOR = "indexExecutor";

    /**
     * Bounded indexer pool: 2 worker threads and a queue of 50. When the queue is full the
     * submission is rejected immediately (AbortPolicy); the caller marks the document FAILED.
     */
    @Bean(name = INDEX_EXECUTOR)
    public ThreadPoolTaskExecutor indexExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("indexer-");
        executor.setDaemon(true);
        executor.initialize();
        return executor;
    }
}
