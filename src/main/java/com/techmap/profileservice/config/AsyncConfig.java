package com.techmap.profileservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    @Bean(name = "taskExecutor")
    public Executor taskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // Kích thước pool
        executor.setCorePoolSize(5);        // số thread luôn chạy
        executor.setMaxPoolSize(10);        // số thread tối đa
        executor.setQueueCapacity(100);     // task queue
        executor.setKeepAliveSeconds(60);

        // Prefix để dễ debug trong log
        executor.setThreadNamePrefix("AsyncExecutor-");

        // Khi queue FULL:
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

        executor.initialize();
        return executor;
    }
}
