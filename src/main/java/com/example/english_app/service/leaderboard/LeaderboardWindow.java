package com.example.english_app.service.leaderboard;

import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.exception.ErrorCode;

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

    public static LeaderboardWindow resolve(LeaderboardPeriod period, LocalDate from, LocalDate to, LocalDate today) {
        if (from == null && to == null) {
            return of(period, today);
        }
        if (from == null || to == null) {
            throw ErrorCode.INVALID_REQUEST.toException("Cần chọn đủ ngày bắt đầu và ngày kết thúc");
        }
        if (from.isAfter(to)) {
            throw ErrorCode.INVALID_REQUEST.toException("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
        }
        if (to.isAfter(today)) {
            throw ErrorCode.INVALID_REQUEST.toException("Không chọn ngày trong tương lai");
        }
        return new LeaderboardWindow(from, to, null);
    }
}
