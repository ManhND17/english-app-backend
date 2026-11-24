package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.dto.response.admin.AdminEngagementResponse;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Activity;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Churn;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Cohort;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Funnel;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Streaks;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.StudyTime;
import com.example.english_app.repository.admin.AdminEngagementStore;
import com.example.english_app.repository.admin.AdminEngagementStore.ActiveWindows;
import com.example.english_app.repository.admin.AdminEngagementStore.CohortSize;
import com.example.english_app.repository.admin.AdminEngagementStore.CohortWeek;
import com.example.english_app.repository.admin.AdminEngagementStore.StreakBands;
import com.example.english_app.repository.admin.AdminEngagementStore.StudyTotals;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminEngagementService {

    static final int MONTH_DAYS = 30;

    private final AdminEngagementStore store;
    private final AdminDashboardProperties properties;
    private final Clock clock;

    /** @throws com.example.english_app.exception.AppException INVALID_REQUEST for a range StatsRange rejects */
    @Transactional(readOnly = true)
    public AdminEngagementResponse engagement(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        StatsRange range = StatsRange.resolve(from, to, today, properties);
        LocalDateTime start = range.from().atStartOfDay();
        LocalDateTime end = range.to().plusDays(1).atStartOfDay();
        LocalDate recentFrom = range.to().minusDays(MONTH_DAYS - 1L);

        StudyTotals study = store.studyTotals(range.from(), range.to().plusDays(1));
        AdminEngagementStore.Funnel funnel = store.funnel(start, end);
        StreakBands streaks = store.streakBands(today);
        return new AdminEngagementResponse(range.from(), range.to(),
                activity(range.to(), store.activeWindows(range.to())),
                studyTime(study),
                new Funnel(funnel.signups(), funnel.placementDone(), funnel.placementSkipped(), funnel.onboarded(),
                        funnel.studied(), funnel.paid()),
                cohorts(range.to(), today),
                new Streaks(streaks.none(), streaks.oneToTwo(), streaks.threeToSix(), streaks.oneToFourWeeks(),
                        streaks.monthOrMore()),
                new Churn(store.lapsedLearners(recentFrom.minusDays(MONTH_DAYS), recentFrom, range.to()),
                        store.deletionRequests(start, end)));
    }

    static Activity activity(LocalDate day, ActiveWindows windows) {
        double averageDau = round1((double) windows.monthLearnerDays() / MONTH_DAYS);
        Integer stickiness = windows.month() == 0 ? null
                : (int) Math.round(windows.monthLearnerDays() * 100.0 / (MONTH_DAYS * windows.month()));
        return new Activity(day, windows.day(), windows.week(), windows.month(), averageDau, stickiness);
    }

    static StudyTime studyTime(StudyTotals totals) {
        boolean studied = totals.learnerDays() > 0;
        return new StudyTime(totals.learners(), totals.learnerDays(), totals.seconds() / 60,
                studied ? (int) Math.round(totals.seconds() / 60.0 / totals.learnerDays()) : null,
                studied ? round1((double) totals.learnerDays() / totals.learners()) : null);
    }

    /** The cohort of {@code to}'s week and the weeks before it; sign-ups after {@code to} are left out. */
    List<Cohort> cohorts(LocalDate to, LocalDate today) {
        int weeks = Math.max(1, properties.getCohortWeeks());
        LocalDate lastWeek = to.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate firstWeek = lastWeek.minusWeeks(weeks - 1L);
        LocalDateTime from = firstWeek.atStartOfDay();
        LocalDateTime until = to.plusDays(1).atStartOfDay();
        Map<LocalDate, Long> sizes = store.cohortSizes(from, until).stream()
                .collect(Collectors.toMap(CohortSize::week, CohortSize::learners));
        Map<LocalDate, Map<Integer, Long>> active = new HashMap<>();
        for (CohortWeek row : store.cohortWeeks(from, until, weeks)) {
            active.computeIfAbsent(row.week(), week -> new HashMap<>()).put(row.weekOffset(), row.learners());
        }
        return buildCohorts(firstWeek, weeks, today, sizes, active);
    }

    static List<Cohort> buildCohorts(LocalDate firstWeek, int weeks, LocalDate today, Map<LocalDate, Long> sizes,
                                     Map<LocalDate, Map<Integer, Long>> active) {
        List<Cohort> cohorts = new ArrayList<>();
        for (int i = 0; i < weeks; i++) {
            LocalDate week = firstWeek.plusWeeks(i);
            long size = sizes.getOrDefault(week, 0L);
            Map<Integer, Long> byOffset = active.getOrDefault(week, Map.of());
            List<Integer> retention = new ArrayList<>();
            for (int k = 0; k < weeks; k++) {
                boolean started = !week.plusWeeks(k).isAfter(today);
                retention.add(started && size > 0
                        ? (int) Math.round(byOffset.getOrDefault(k, 0L) * 100.0 / size) : null);
            }
            cohorts.add(new Cohort(week, size, retention));
        }
        return cohorts;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
