package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse.Bucket;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StatsGranularity;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.admin.AdminDashboardStore;
import com.example.english_app.repository.admin.AdminDashboardStore.CountPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.MoneyPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.PlanRevenue;
import com.example.english_app.repository.admin.AdminDashboardStore.SignupPoint;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminDashboardStatsServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);

    private final AdminDashboardStore store = mock(AdminDashboardStore.class);
    private final Clock clock = Clock.fixed(
            ZonedDateTime.of(TODAY.atTime(10, 0), AppTimeZone.ZONE).toInstant(), AppTimeZone.ZONE);
    private final AdminDashboardStatsService service =
            new AdminDashboardStatsService(store, new AdminDashboardProperties(), clock);

    @Test
    void defaultsToTheLast30DaysComparedWithThe30DaysBefore() {
        AdminDashboardStatsResponse stats = service.stats(null, null, null);

        assertThat(stats.from()).isEqualTo(LocalDate.of(2026, 10, 25));
        assertThat(stats.to()).isEqualTo(TODAY);
        assertThat(stats.previousFrom()).isEqualTo(LocalDate.of(2026, 9, 25));
        assertThat(stats.previousTo()).isEqualTo(LocalDate.of(2026, 10, 24));
        assertThat(stats.granularity()).isEqualTo(StatsGranularity.DAY);
        assertThat(stats.buckets()).hasSize(30);
    }

    @Test
    void rejectsARangeThatEndsBeforeItStarts() {
        assertThatThrownBy(() -> service.stats(TODAY, TODAY.minusDays(1), null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void acceptsAYearAndRejectsOneDayMore() {
        assertThat(service.stats(TODAY.minusDays(365), TODAY, null).buckets()).isNotEmpty();

        assertThatThrownBy(() -> service.stats(TODAY.minusDays(366), TODAY, null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void choosesDaysThenWeeksThenMonthsAsTheRangeGrows() {
        assertThat(AdminDashboardStatsService.defaultGranularity(62)).isEqualTo(StatsGranularity.DAY);
        assertThat(AdminDashboardStatsService.defaultGranularity(63)).isEqualTo(StatsGranularity.WEEK);
        assertThat(AdminDashboardStatsService.defaultGranularity(182)).isEqualTo(StatsGranularity.WEEK);
        assertThat(AdminDashboardStatsService.defaultGranularity(183)).isEqualTo(StatsGranularity.MONTH);
    }

    @Test
    void weeklyBucketsStartOnMondayAndAreClippedToTheRange() {
        LocalDate wednesday = LocalDate.of(2026, 11, 4);
        LocalDate tuesday = LocalDate.of(2026, 11, 17);
        when(store.signupSeries(eq(StatsGranularity.WEEK), any(), any())).thenReturn(List.of(
                new SignupPoint(LocalDate.of(2026, 11, 2), 3, 2),
                new SignupPoint(LocalDate.of(2026, 11, 16), 1, 1)));

        List<Bucket> buckets = service.stats(wednesday, tuesday, StatsGranularity.WEEK).buckets();

        assertThat(buckets).extracting(Bucket::from, Bucket::to, Bucket::signups).containsExactly(
                tuple(wednesday, LocalDate.of(2026, 11, 8), 3L),
                tuple(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 15), 0L),
                tuple(LocalDate.of(2026, 11, 16), tuesday, 1L));
    }

    @Test
    void totalsAddUpBucketsAndNetRevenueIsAfterRefundsAndTheStoreFee() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 3);
        when(store.signupSeries(eq(StatsGranularity.DAY), eq(from.atStartOfDay()), any())).thenReturn(List.of(
                new SignupPoint(from, 4, 3), new SignupPoint(to, 1, 0)));
        when(store.purchaseSeries(eq(StatsGranularity.DAY), eq(from.atStartOfDay()), any())).thenReturn(List.of(
                new MoneyPoint(from, 1, new BigDecimal("99000")), new MoneyPoint(to, 1, new BigDecimal("101000"))));
        when(store.refundSeries(eq(StatsGranularity.DAY), eq(from.atStartOfDay()), any())).thenReturn(List.of(
                new MoneyPoint(to, 1, new BigDecimal("50000"))));
        when(store.activeLearnerSeries(StatsGranularity.DAY, from, to.plusDays(1))).thenReturn(List.of(
                new CountPoint(from, 5), new CountPoint(to, 5)));
        when(store.activeLearners(from, to.plusDays(1))).thenReturn(7L);
        when(store.purchasesByPlan(any(), any())).thenReturn(List.of(
                new PlanRevenue(PlanName.PRO_MAX, 1, new BigDecimal("101000")),
                new PlanRevenue(PlanName.PREMIUM, 1, new BigDecimal("99000"))));

        AdminDashboardStatsResponse stats = service.stats(from, to, StatsGranularity.DAY);

        assertThat(stats.current().signups()).isEqualTo(5);
        assertThat(stats.current().newStudents()).isEqualTo(3);
        // Distinct learners of the whole period, not the sum of the days.
        assertThat(stats.current().activeLearners()).isEqualTo(7);
        assertThat(stats.current().orders()).isEqualTo(2);
        assertThat(stats.current().grossRevenue()).isEqualByComparingTo("200000");
        assertThat(stats.current().refunds()).isEqualTo(1);
        assertThat(stats.current().refunded()).isEqualByComparingTo("50000");
        assertThat(stats.current().netRevenue()).isEqualByComparingTo("127500");
        assertThat(stats.buckets()).extracting(Bucket::grossRevenue)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("99000"), BigDecimal.ZERO, new BigDecimal("101000"));
        assertThat(stats.revenueByPlan()).extracting(AdminDashboardStatsResponse.PlanRevenue::plan)
                .containsExactly(PlanName.PREMIUM, PlanName.PRO_MAX);
    }

    @Test
    void thePreviousPeriodIsQueriedWithTheSameLengthRightBefore() {
        LocalDate from = LocalDate.of(2026, 11, 11);
        LocalDate to = LocalDate.of(2026, 11, 20);

        service.stats(from, to, StatsGranularity.DAY);

        verify(store).activeLearners(LocalDate.of(2026, 11, 1), from);
        verify(store).signupSeries(StatsGranularity.DAY, LocalDate.of(2026, 11, 1).atStartOfDay(),
                from.atStartOfDay());
    }
}
