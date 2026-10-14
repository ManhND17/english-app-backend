package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.classroom.ClassPlanExpiryService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** End-of-day cleanup: takes students out of courses their plan no longer covers (ClassPlanExpiryService). */
@Component
@RequiredArgsConstructor
public class ClassPlanExpiryJob {

    private final ClassPlanExpiryService classPlanExpiryService;

    @Scheduled(cron = "${classroom.plan-expiry.cron:0 0 0 * * *}", zone = AppTimeZone.ID)
    public void removeStudentsWithoutPlan() {
        classPlanExpiryService.removeStudentsWithoutPlan();
    }
}
