package com.example.english_app.service.league;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.dto.response.leaderboard.LeaderboardJobRunResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class AdminLeagueService {

    private static final int MAX_RUNS = 100;
    private static final long STALE_RUN_MINUTES = 60;

    private final LeagueService leagueService;
    private final LeaderboardJobRunStore jobRunStore;
    private final LeagueProperties properties;
    private final TaskExecutor taskExecutor;
    private final Clock clock;

    public AdminLeagueService(LeagueService leagueService, LeaderboardJobRunStore jobRunStore,
                              LeagueProperties properties, @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                              Clock clock) {
        this.leagueService = leagueService;
        this.jobRunStore = jobRunStore;
        this.properties = properties;
        this.taskExecutor = taskExecutor;
        this.clock = clock;
    }

    /** Columns are reused: globalNotifications = notifications, courseCount = cohorts settled, courseNotifications = students placed. */
    public List<LeaderboardJobRunResponse> runs(int limit) {
        return jobRunStore.recent(LeagueService.JOB_TYPE, Math.clamp(limit, 1, MAX_RUNS)).stream()
                .map(r -> new LeaderboardJobRunResponse(r.id(), r.jobType(), r.runDate(), r.status(), r.dryRun(),
                        r.globalNotifications(), r.courseCount(), r.courseNotifications(), r.error(),
                        r.startedAt(), r.finishedAt()))
                .toList();
    }

    /** Runs today's league maintenance in the background; repeating it is harmless. */
    public void rerun(Long adminId) {
        if (!properties.isEnabled()) {
            throw ErrorCode.LEAGUE_DISABLED.toException();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDateTime staleBefore = AppTimeZone.now().minusMinutes(STALE_RUN_MINUTES);
        if (jobRunStore.isRunning(LeagueService.JOB_TYPE, today, staleBefore)) {
            throw ErrorCode.LEADERBOARD_JOB_RUNNING.toException();
        }
        log.info("League daily job re-run requested by adminId={}", adminId);
        taskExecutor.execute(() -> leagueService.runTracked(today));
    }
}
