package com.example.english_app.service.leaderboard;

import com.example.english_app.entity.enums.LeaderboardPeriod;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

/** Inclusive date range of a leaderboard period; weeks start on Monday, like the course weeks. */
public record LeaderboardWindow(LocalDate start, LocalDate end, LocalDateTime resetsAt) {

    private static final LocalDate ALL_TIME_START = LocalDate.of(2000, 1, 1);

    public static LeaderboardWindow of(LeaderboardPeriod period, LocalDate today) {
        return switch (period) {
            case DAILY -> new LeaderboardWindow(today, today, today.plusDays(1).atStartOfDay());
            case WEEKLY -> {
                LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new LeaderboardWindow(monday, monday.plusDays(6), monday.plusWeeks(1).atStartOfDay());
            }
            case MONTHLY -> {
                LocalDate first = today.withDayOfMonth(1);
                yield new LeaderboardWindow(first, first.plusMonths(1).minusDays(1), first.plusMonths(1).atStartOfDay());
            }
            case ALL_TIME -> new LeaderboardWindow(ALL_TIME_START, today, null);
        };
    }
}
