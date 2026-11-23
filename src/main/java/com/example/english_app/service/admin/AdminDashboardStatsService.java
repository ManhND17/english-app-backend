package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse.Bucket;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse.PlanRevenue;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse.Totals;
import com.example.english_app.entity.enums.StatsGranularity;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.admin.AdminDashboardStore;
import com.example.english_app.repository.admin.AdminDashboardStore.CountPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.MoneyPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.SignupPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminDashboardStatsService {

    static final int DAILY_UP_TO_DAYS = 62;
    static final int WEEKLY_UP_TO_DAYS = 182;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final AdminDashboardStore store;
    private final AdminDashboardProperties properties;
    private final Clock clock;

    /** Same setting as the subscription insights, so both pages show the same net revenue. */
    @Value("${app.billing.store-fee-percent:15}")
    private int storeFeePercent = 15;

    /**
     * {@code from}/{@code to} default to the last {@code statsDefaultDays} days; a null granularity is chosen from
     * the length of the range.
     *
     * @throws AppException INVALID_REQUEST when from is after to, or the range is longer than statsMaxDays
     */
    @Transactional(readOnly = true)
    public AdminDashboardStatsResponse stats(LocalDate from, LocalDate to, StatsGranularity granularity) {
        LocalDate end = to != null ? to : LocalDate.now(clock);
        LocalDate start = from != null ? from : end.minusDays(properties.getStatsDefaultDays() - 1L);
        if (start.isAfter(end)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày bắt đầu phải trước ngày kết thúc");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > properties.getStatsMaxDays()) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Chỉ xem được tối đa " + properties.getStatsMaxDays() + " ngày");
        }
        StatsGranularity unit = granularity != null ? granularity : defaultGranularity(days);
        LocalDate previousTo = start.minusDays(1);
        LocalDate previousFrom = start.minusDays(days);

        Series current = series(unit, start, end);
        Series previous = series(unit, previousFrom, previousTo);
        List<PlanRevenue> byPlan = store.purchasesByPlan(start.atStartOfDay(), end.plusDays(1).atStartOfDay())
                .stream()
                .map(row -> new PlanRevenue(row.plan(), row.orders(), orZero(row.amount())))
                .sorted(Comparator.comparing(PlanRevenue::plan))
                .toList();

        return new AdminDashboardStatsResponse(start, end, previousFrom, previousTo, unit, storeFeePercent,
                totals(current, store.activeLearners(start, end.plusDays(1))),
                totals(previous, store.activeLearners(previousFrom, start)),
                buckets(unit, start, end, current), byPlan);
    }

    static StatsGranularity defaultGranularity(long days) {
        if (days <= DAILY_UP_TO_DAYS) {
            return StatsGranularity.DAY;
        }
        return days <= WEEKLY_UP_TO_DAYS ? StatsGranularity.WEEK : StatsGranularity.MONTH;
    }

    private Series series(StatsGranularity unit, LocalDate from, LocalDate to) {
        LocalDateTime a = from.atStartOfDay();
        LocalDateTime b = to.plusDays(1).atStartOfDay();
        return new Series(
                byBucket(store.signupSeries(unit, a, b), SignupPoint::bucket),
                byBucket(store.activeLearnerSeries(unit, from, to.plusDays(1)), CountPoint::bucket),
                byBucket(store.purchaseSeries(unit, a, b), MoneyPoint::bucket),
                byBucket(store.refundSeries(unit, a, b), MoneyPoint::bucket));
    }

    private Totals totals(Series series, long activeLearners) {
        long signups = series.signups.values().stream().mapToLong(SignupPoint::total).sum();
        long students = series.signups.values().stream().mapToLong(SignupPoint::students).sum();
        long orders = series.purchases.values().stream().mapToLong(MoneyPoint::count).sum();
        long refunds = series.refunds.values().stream().mapToLong(MoneyPoint::count).sum();
        BigDecimal gross = sum(series.purchases);
        BigDecimal refunded = sum(series.refunds);
        return new Totals(signups, students, activeLearners, orders, gross, refunds, refunded,
                afterStoreFee(gross.subtract(refunded)));
    }

    /** Walks bucket starts the way date_trunc computes them, clipping the first and last bucket to the range. */
    static List<Bucket> buckets(StatsGranularity unit, LocalDate from, LocalDate to, Series series) {
        List<Bucket> buckets = new ArrayList<>();
        for (LocalDate key = truncate(unit, from); !key.isAfter(to); key = next(unit, key)) {
            LocalDate bucketFrom = key.isBefore(from) ? from : key;
            LocalDate last = next(unit, key).minusDays(1);
            LocalDate bucketTo = last.isAfter(to) ? to : last;
            SignupPoint signups = series.signups.get(key);
            CountPoint active = series.activeLearners.get(key);
            MoneyPoint paid = series.purchases.get(key);
            MoneyPoint refunded = series.refunds.get(key);
            buckets.add(new Bucket(bucketFrom, bucketTo,
                    signups != null ? signups.total() : 0,
                    signups != null ? signups.students() : 0,
                    active != null ? active.total() : 0,
                    paid != null ? paid.count() : 0,
                    paid != null ? orZero(paid.amount()) : BigDecimal.ZERO,
                    refunded != null ? orZero(refunded.amount()) : BigDecimal.ZERO));
        }
        return buckets;
    }

    static LocalDate truncate(StatsGranularity unit, LocalDate day) {
        return switch (unit) {
            case DAY -> day;
            case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> day.withDayOfMonth(1);
        };
    }

    private static LocalDate next(StatsGranularity unit, LocalDate key) {
        return switch (unit) {
            case DAY -> key.plusDays(1);
            case WEEK -> key.plusWeeks(1);
            case MONTH -> key.plusMonths(1);
        };
    }

    private BigDecimal afterStoreFee(BigDecimal amount) {
        return amount.multiply(HUNDRED.subtract(BigDecimal.valueOf(storeFeePercent)))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal sum(Map<LocalDate, MoneyPoint> points) {
        return points.values().stream().map(point -> orZero(point.amount())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static <T> Map<LocalDate, T> byBucket(List<T> points, Function<T, LocalDate> key) {
        return points.stream().collect(Collectors.toMap(key, Function.identity()));
    }

    record Series(Map<LocalDate, SignupPoint> signups, Map<LocalDate, CountPoint> activeLearners,
                  Map<LocalDate, MoneyPoint> purchases, Map<LocalDate, MoneyPoint> refunds) {
    }
}
