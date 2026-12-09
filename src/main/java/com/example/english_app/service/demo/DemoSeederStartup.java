package com.example.english_app.service.demo;

import com.example.english_app.exception.AppException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("${demo.seeder.enabled:false} and ${demo.seeder.run-on-startup:false}")
class DemoSeederStartup {

    private final DemoStudentSeeder seeder;

    @EventListener(ApplicationReadyEvent.class)
    void seedIfEmpty() {
        if (seeder.hasDemoAccounts()) {
            log.info("Demo accounts already exist, startup seeding skipped");
            return;
        }
        try {
            seeder.startReseed();
        } catch (AppException exception) {
            // A misconfigured seeder must not stop the application from starting.
            log.error("Demo seeding at startup skipped: {}", exception.getMessage());
        }
    }
}
