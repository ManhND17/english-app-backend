package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.service.league.LeagueService;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Shortly after midnight: settles finished league weeks, places the new one and sends results. Off by default. */
@Component
@RequiredArgsConstructor
public class LeagueJob {

    private final LeagueService leagueService;
    private final LeagueProperties properties;

    @Scheduled(cron = "${league.cron:0 5 0 * * *}", zone = AppTimeZone.ID)
    @SchedulerLock(name = "leagueDailyJob", lockAtMostFor = "PT45M", lockAtLeastFor = "PT2M")
    public void run() {
        if (!properties.isEnabled()) {
            return;
        }
        leagueService.runTracked(LocalDate.now(AppTimeZone.ZONE));
    }
}
