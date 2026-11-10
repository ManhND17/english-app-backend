package com.example.english_app.config;

import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Boot skips its own applicationTaskExecutor when any other Executor bean exists (the worker configs define scheduled
 * ones), but the admin leaderboard/league services inject it by name.
 */
@Configuration
public class ApplicationTaskExecutorConfiguration {

    @Bean(name = "applicationTaskExecutor")
    public ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.build();
    }
}
