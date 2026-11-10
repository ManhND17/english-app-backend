package com.example.english_app.config;

import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Spring Boot only creates {@code applicationTaskExecutor} when the context has no other {@code Executor} bean.
 * The worker configurations define scheduled executors (which are {@code Executor}s), so Boot backs off and the
 * admin leaderboard/league services, which inject that bean by name, would fail to start. Define it explicitly with
 * the same builder (and {@code spring.task.execution.*} properties) Boot would have used.
 */
@Configuration
public class ApplicationTaskExecutorConfiguration {

    @Bean(name = "applicationTaskExecutor")
    public ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.build();
    }
}
