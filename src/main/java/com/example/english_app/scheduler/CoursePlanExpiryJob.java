package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.course.CoursePlanExpiryService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** End-of-day cleanup: takes students out of courses their plan no longer covers (CoursePlanExpiryService). */
@Component
@RequiredArgsConstructor
public class CoursePlanExpiryJob {

    private final CoursePlanExpiryService coursePlanExpiryService;

    @Scheduled(cron = "${course.plan-expiry.cron:0 0 0 * * *}", zone = AppTimeZone.ID)
    public void removeStudentsWithoutPlan() {
        coursePlanExpiryService.removeStudentsWithoutPlan();
    }
}
