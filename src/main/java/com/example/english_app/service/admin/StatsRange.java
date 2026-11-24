package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** An inclusive range of business days for the admin statistics. */
record StatsRange(LocalDate from, LocalDate to, long days) {

    /**
     * {@code from}/{@code to} default to the last {@code statsDefaultDays} days ending today.
     *
     * @throws AppException INVALID_REQUEST when from is after to, or the range is longer than statsMaxDays
     */
    static StatsRange resolve(LocalDate from, LocalDate to, LocalDate today, AdminDashboardProperties properties) {
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(properties.getStatsDefaultDays() - 1L);
        if (start.isAfter(end)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày bắt đầu phải trước ngày kết thúc");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > properties.getStatsMaxDays()) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Chỉ xem được tối đa " + properties.getStatsMaxDays() + " ngày");
        }
        return new StatsRange(start, end, days);
    }
}
