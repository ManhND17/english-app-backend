package com.example.english_app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** A clock in the business zone, so "today" and week boundaries can be tested without touching the server zone. */
@Configuration
public class BusinessClockConfig {

    @Bean
    public Clock businessClock() {
        return Clock.system(AppTimeZone.ZONE);
    }
}
