package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.classroom.EnrollmentLifecycleService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cleans up expired/ineligible pending enrollment requests nightly and reminds admins daily about requests waiting
 * past {@code classroom.enrollment.remind-after}.
 */
@Component
@RequiredArgsConstructor
public class EnrollmentMaintenanceJob {

    private final EnrollmentLifecycleService enrollmentLifecycleService;

    @Scheduled(cron = "${classroom.enrollment.cleanup-cron:0 10 0 * * *}", zone = AppTimeZone.ID)
    public void cleanupPendingRequests() {
        enrollmentLifecycleService.runDailyCleanup();
    }

    @Scheduled(cron = "${classroom.enrollment.reminder-cron:0 0 9 * * *}", zone = AppTimeZone.ID)
    public void remindStalePendingRequests() {
        enrollmentLifecycleService.remindStalePendingRequests();
    }
}

