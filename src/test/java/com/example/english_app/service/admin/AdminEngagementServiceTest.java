package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.admin.AdminEngagementResponse;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Activity;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.Cohort;
import com.example.english_app.dto.response.admin.AdminEngagementResponse.StudyTime;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.admin.AdminEngagementStore;
import com.example.english_app.repository.admin.AdminEngagementStore.ActiveWindows;
import com.example.english_app.repository.admin.AdminEngagementStore.CohortSize;
import com.example.english_app.repository.admin.AdminEngagementStore.CohortWeek;
import com.example.english_app.repository.admin.AdminEngagementStore.Funnel;
import com.example.english_app.repository.admin.AdminEngagementStore.StreakBands;
import com.example.english_app.repository.admin.AdminEngagementStore.StudyTotals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminEngagementServiceTest {

    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);

    private final AdminEngagementStore store = mock(AdminEngagementStore.class);
    private final AdminDashboardProperties properties = new AdminDashboardProperties();
    private final AdminEngagementService service = new AdminEngagementService(store, properties, Clock.fixed(
            ZonedDateTime.of(TODAY.atTime(9, 0), AppTimeZone.ZONE).toInstant(), AppTimeZone.ZONE));

    @BeforeEach
    void emptyStore() {
        when(store.activeWindows(any())).thenReturn(new ActiveWindows(0, 0, 0, 0));
        when(store.studyTotals(any(), any())).thenReturn(new StudyTotals(0, 0, 0));
        when(store.funnel(any(), any())).thenReturn(new Funnel(0, 0, 0, 0, 0, 0));
        when(store.streakBands(any())).thenReturn(new StreakBands(0, 0, 0, 0, 0));
    }

    @Test
    void stickinessIsTheAverageDailyLearnersOverTheMonthlyOnes() {
        Activity activity = AdminEngagementService.activity(TODAY, new ActiveWindows(12, 40, 100, 450));

        assertThat(activity.averageDau()).isEqualTo(15.0);
        assertThat(activity.stickiness()).isEqualTo(15);
        assertThat(AdminEngagementService.activity(TODAY, new ActiveWindows(0, 0, 0, 0)).stickiness()).isNull();
    }

    @Test
    void studyTimeAveragesArePerLearnerDayAndNullWhenNobodyStudied() {
        StudyTime time = AdminEngagementService.studyTime(new StudyTotals(4, 10, 10 * 25 * 60 + 30));

        assertThat(time.totalMinutes()).isEqualTo(250);
        assertThat(time.averageMinutesPerDay()).isEqualTo(25);
        assertThat(time.averageDaysPerLearner()).isEqualTo(2.5);
        StudyTime none = AdminEngagementService.studyTime(new StudyTotals(0, 0, 0));
        assertThat(none.averageMinutesPerDay()).isNull();
        assertThat(none.averageDaysPerLearner()).isNull();
    }

    @Test
    void cohortRetentionIsNullForWeeksNotStartedAndForEmptyCohorts() {
        LocalDate first = LocalDate.of(2026, 11, 9);
        List<Cohort> cohorts = AdminEngagementService.buildCohorts(first, 3, TODAY,
                Map.of(first, 4L, first.plusWeeks(2), 2L),
                Map.of(first, Map.of(0, 4L, 1, 1L), first.plusWeeks(2), Map.of(0, 1L)));

        assertThat(cohorts).extracting(Cohort::week).containsExactly(first, first.plusWeeks(1), first.plusWeeks(2));
        assertThat(cohorts.get(0).retention()).containsExactly(100, 25, 0);
        assertThat(cohorts.get(1).size()).isZero();
        assertThat(cohorts.get(1).retention()).containsOnlyNulls();
        // This week has begun; the next two have not.
        assertThat(cohorts.get(2).retention()).isEqualTo(Arrays.asList(50, null, null));
    }

    @Test
    void cohortsCoverTheConfiguredWeeksEndingWithTheWeekOfToAndStopAtTo() {
        properties.setCohortWeeks(4);
        LocalDate to = LocalDate.of(2026, 11, 18);
        when(store.cohortSizes(any(), any())).thenReturn(List.of(new CohortSize(LocalDate.of(2026, 10, 26), 3)));
        when(store.cohortWeeks(any(), any(), anyInt())).thenReturn(List.of(
                new CohortWeek(LocalDate.of(2026, 10, 26), 1, 3)));

        List<Cohort> cohorts = service.cohorts(to, TODAY);

        assertThat(cohorts).extracting(Cohort::week).containsExactly(LocalDate.of(2026, 10, 26),
                LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 16));
        assertThat(cohorts.getFirst().retention().get(1)).isEqualTo(100);
        verify(store).cohortSizes(LocalDate.of(2026, 10, 26).atStartOfDay(), to.plusDays(1).atStartOfDay());
        verify(store).cohortWeeks(LocalDate.of(2026, 10, 26).atStartOfDay(), to.plusDays(1).atStartOfDay(), 4);
    }

    @Test
    void lapsedLearnersStudiedInThePreviousThirtyDaysButNotTheLastThirty() {
        AdminEngagementResponse response = service.engagement(null, TODAY);

        assertThat(response.from()).isEqualTo(TODAY.minusDays(29));
        verify(store).lapsedLearners(TODAY.minusDays(59), TODAY.minusDays(29), TODAY);
        verify(store).activeWindows(TODAY);
        verify(store).studyTotals(TODAY.minusDays(29), TODAY.plusDays(1));
    }

    @Test
    void rejectsARangeLongerThanAYear() {
        assertThatThrownBy(() -> service.engagement(TODAY.minusDays(366), TODAY)).isInstanceOf(AppException.class);
    }
}
