package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.leaderboard.LeaderboardNotificationService;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Evening ranking notifications for the whole system and for each running course. Off by default; with
 * dry-run on it ranks, snapshots and logs what it would send without sending anything.
 */
@Component
@RequiredArgsConstructor
public class LeaderboardNotificationJob {

    private final LeaderboardNotificationService notificationService;

    @Value("${leaderboard.notification.enabled:false}")
    private boolean enabled;
    @Value("${leaderboard.notification.dry-run:false}")
    private boolean dryRun;

    @Scheduled(cron = "${leaderboard.notification.cron:0 30 19 * * *}", zone = AppTimeZone.ID)
    @SchedulerLock(name = "leaderboardNotificationJob", lockAtMostFor = "PT45M", lockAtLeastFor = "PT5M")
    public void run() {
        if (!enabled) {
            return;
        }
        notificationService.runDaily(LocalDate.now(AppTimeZone.ZONE), dryRun);
    }
}
