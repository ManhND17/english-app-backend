package com.example.english_app.service.subscription;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Actions;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Cohort;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Day;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.FreeLimit;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Grants;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Month;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Period;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.PlanStats;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse.Snapshot;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreOrderKind;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository.LastActiveDay;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.subscription.AiLimitHitStore;
import com.example.english_app.repository.subscription.StoreOrderRepository;
import com.example.english_app.repository.subscription.StoreOrderRepository.OrderRow;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository.InsightRow;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository.GrantRow;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Statistics for the admin's subscription page. Google Play purchases are the paid plans; plans granted by hand are
 * counted apart, and older online payments are left out. A learner's purchases are merged into continuous paid spans,
 * so a plan change or a renewal is not counted as leaving and coming back.
 */
@Service
@RequiredArgsConstructor
public class SubscriptionInsightsService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;
    static final int MONTHS = 12;
    static final int COHORTS = 6;
    static final int RETENTION_MONTHS = 3;
    static final int STUDYING_DAYS = 7;
    /** A shorter gap between two purchases (a plan change, a renewal charged late) is not leaving. */
    static final Duration GAP = Duration.ofDays(1);
    private static final List<PlanName> PAID_PLANS = List.of(PlanName.PREMIUM, PlanName.PRO_MAX);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final StoreSubscriptionRepository storeSubscriptionRepository;
    private final StoreOrderRepository storeOrderRepository;
    private final UserSubscriptionRepository userSubscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final StudentDailyActivityRepository activityRepository;
    private final AiLimitHitStore limitHitStore;

    /** Google Play's service fee on subscriptions, in percent. */
    @Value("${app.billing.store-fee-percent:15}")
    private int storeFeePercent = 15;

    /** {@code from}/{@code to} default to the last 30 days; at most a year. */
    @Transactional(readOnly = true)
    public SubscriptionInsightsResponse insights(LocalDate from, LocalDate to, boolean includeSandbox) {
        return insights(from, to, includeSandbox, AppTimeZone.now());
    }

    SubscriptionInsightsResponse insights(LocalDate from, LocalDate to, boolean includeSandbox, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày bắt đầu phải trước ngày kết thúc");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_DAYS) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ xem được tối đa " + MAX_DAYS + " ngày");
        }
        LocalDate previousTo = start.minusDays(1);
        LocalDate previousFrom = start.minusDays(days);
        LocalDate firstMonth = YearMonth.from(end).minusMonths(MONTHS - 1L).atDay(1);

        Set<StoreEnvironment> environments = includeSandbox
                ? EnumSet.allOf(StoreEnvironment.class) : EnumSet.of(StoreEnvironment.PRODUCTION);
        List<InsightRow> rows = storeSubscriptionRepository.findForInsights(environments);
        LocalDate since = previousFrom.isBefore(firstMonth) ? previousFrom : firstMonth;
        List<OrderRow> orders = storeOrderRepository.findForInsights(environments, since.atStartOfDay());
        Map<PlanName, SubscriptionPlan> plans = planRepository.findAll().stream()
                .collect(Collectors.toMap(SubscriptionPlan::getName, plan -> plan, (a, b) -> a));
        Learners learners = Learners.of(rows);

        List<InsightRow> running = rows.stream().filter(row -> isRunning(row, now)).toList();
        Set<Long> runningLearners = running.stream().map(InsightRow::userId).collect(Collectors.toSet());
        Map<Long, LocalDate> lastActive = runningLearners.isEmpty() ? Map.of()
                : activityRepository.findLastActiveDays(runningLearners).stream()
                        .collect(Collectors.toMap(LastActiveDay::studentId, LastActiveDay::day, (a, b) -> a));
        LocalDate studiedSince = today.minusDays(STUDYING_DAYS - 1L);
        Predicate<Long> studying = learner -> {
            LocalDate day = lastActive.get(learner);
            return day != null && !day.isBefore(studiedSince);
        };
        List<GrantRow> grants = userSubscriptionRepository.findAdminGrants();

        Period current = period(start, end, orders, learners, now);
        return new SubscriptionInsightsResponse(
                start, end, previousFrom, previousTo, includeSandbox, storeFeePercent,
                current,
                period(previousFrom, previousTo, orders, learners, now),
                snapshot(running, plans),
                actions(running, rows, grants, runningLearners, studying, now),
                months(firstMonth, orders, learners, now),
                planStats(start, end, rows, running, orders, learners, plans, studying, now),
                cohorts(end, learners, now),
                grants(start, end, grants, learners, now),
                freeLimit(start, end.isAfter(today) ? today : end, plans, learners));
    }

    private Period period(LocalDate from, LocalDate to, List<OrderRow> orders, Learners learners, LocalDateTime now) {
        LocalDateTime a = from.atStartOfDay();
        LocalDateTime b = to.plusDays(1).atStartOfDay();
        List<OrderRow> paid = orders.stream().filter(order -> within(order.purchasedAt(), a, b)).toList();
        List<OrderRow> refunded = orders.stream().filter(order -> within(order.refundedAt(), a, b)).toList();
        BigDecimal gross = sum(paid);
        BigDecimal refunds = sum(refunded);
        long renewals = count(paid, StoreOrderKind.RENEWAL);
        long lost = learners.lost(a, b, now, null);
        List<Long> signups = userRepository.findStudentIdsCreatedBetween(a, b);
        long converted = signups.stream().filter(learners::everPaid).count();
        return new Period(gross, refunds, net(gross.subtract(refunds)), paid.size(), renewals,
                count(paid, StoreOrderKind.UPGRADE), count(paid, StoreOrderKind.DOWNGRADE), refunded.size(),
                learners.started(a, b, true), learners.started(a, b, false), lost,
                rate(renewals, renewals + lost), signups.size(), converted, rate(converted, signups.size()),
                learners.activeAt(lastMoment(b, now)));
    }

    private static Snapshot snapshot(List<InsightRow> running, Map<PlanName, SubscriptionPlan> plans) {
        Map<PlanName, Long> byPlan = new EnumMap<>(PlanName.class);
        PAID_PLANS.forEach(plan -> byPlan.put(plan, running.stream()
                .filter(row -> row.plan() == plan).map(InsightRow::userId).distinct().count()));
        BigDecimal monthly = running.stream()
                .map(row -> plans.get(row.plan()))
                .filter(plan -> plan != null && plan.getDurationDays() != null && plan.getDurationDays() > 0)
                .map(plan -> plan.getPrice().multiply(BigDecimal.valueOf(30))
                        .divide(BigDecimal.valueOf(plan.getDurationDays()), 2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long autoRenewing = running.stream().filter(row -> Boolean.TRUE.equals(row.autoRenewing())).count();
        return new Snapshot(running.stream().map(InsightRow::userId).distinct().count(), byPlan, monthly,
                running.size(), autoRenewing, rate(autoRenewing, running.size()));
    }

    private static Actions actions(List<InsightRow> running, List<InsightRow> rows, List<GrantRow> grants,
                                   Set<Long> runningLearners, Predicate<Long> studying, LocalDateTime now) {
        LocalDateTime soon = now.plusDays(AdminSubscriptionService.ENDING_SOON_DAYS);
        List<InsightRow> noRenew = running.stream().filter(row -> Boolean.FALSE.equals(row.autoRenewing())).toList();
        return new Actions(
                noRenew.size(),
                noRenew.stream().filter(row -> !end(row).isAfter(soon)).count(),
                rows.stream().filter(row -> row.state() == StoreSubscriptionState.IN_GRACE_PERIOD
                        || row.state() == StoreSubscriptionState.ON_HOLD).count(),
                running.stream().filter(row -> Boolean.FALSE.equals(row.acknowledged())).count(),
                grants.stream().filter(grant -> isRunning(grant, now) && !grant.endDate().isAfter(soon)).count(),
                runningLearners.stream().filter(studying.negate()).count(),
                AdminSubscriptionService.ENDING_SOON_DAYS,
                AdminSubscriptionService.INACTIVE_DAYS);
    }

    private static List<Month> months(LocalDate firstMonth, List<OrderRow> orders, Learners learners,
                                      LocalDateTime now) {
        List<Month> months = new ArrayList<>();
        for (int i = 0; i < MONTHS; i++) {
            LocalDate month = firstMonth.plusMonths(i);
            LocalDateTime a = month.atStartOfDay();
            LocalDateTime b = month.plusMonths(1).atStartOfDay();
            List<OrderRow> paid = orders.stream().filter(order -> within(order.purchasedAt(), a, b)).toList();
            months.add(new Month(month,
                    learners.started(a, b, true), learners.started(a, b, false), learners.lost(a, b, now, null),
                    count(paid, StoreOrderKind.RENEWAL), count(paid, StoreOrderKind.UPGRADE),
                    count(paid, StoreOrderKind.DOWNGRADE),
                    orders.stream().filter(order -> within(order.refundedAt(), a, b)).count(),
                    sum(paid),
                    a.isAfter(now) ? 0 : learners.activeAt(lastMoment(b, now))));
        }
        return months;
    }

    private List<PlanStats> planStats(LocalDate from, LocalDate to, List<InsightRow> rows, List<InsightRow> running,
                                      List<OrderRow> orders, Learners learners, Map<PlanName, SubscriptionPlan> plans,
                                      Predicate<Long> studying, LocalDateTime now) {
        LocalDateTime a = from.atStartOfDay();
        LocalDateTime b = to.plusDays(1).atStartOfDay();
        Map<PlanName, Long> courses = new EnumMap<>(PlanName.class);
        courseRepository.countOpenByRequiredPlan().forEach(row -> courses.merge(
                row.plan() != null ? row.plan() : PlanName.PREMIUM, row.total(), Long::sum));

        List<PlanStats> stats = new ArrayList<>();
        for (PlanName name : PAID_PLANS) {
            SubscriptionPlan plan = plans.get(name);
            if (plan == null) {
                continue;
            }
            List<OrderRow> paid = orders.stream()
                    .filter(order -> order.plan() == name && within(order.purchasedAt(), a, b)).toList();
            long renewals = count(paid, StoreOrderKind.RENEWAL);
            long lost = learners.lost(a, b, now, name);
            Set<Long> onPlan = running.stream().filter(row -> row.plan() == name)
                    .map(InsightRow::userId).collect(Collectors.toSet());
            List<Long> lengths = rows.stream().filter(row -> row.plan() == name)
                    .map(row -> Duration.between(start(row), earlier(end(row), now)).toDays())
                    .filter(length -> length >= 0).toList();
            stats.add(new PlanStats(name, plan.getPrice(), plan.getDurationDays(), onPlan.size(), sum(paid),
                    paid.size(), rate(renewals, renewals + lost), rate(onPlan.stream().filter(studying).count(),
                    onPlan.size()), courses.getOrDefault(name, 0L),
                    lengths.isEmpty() ? null
                            : (int) Math.round(lengths.stream().mapToLong(Long::longValue).average().orElse(0))));
        }
        return stats;
    }

    private static List<Cohort> cohorts(LocalDate end, Learners learners, LocalDateTime now) {
        List<Cohort> cohorts = new ArrayList<>();
        YearMonth last = YearMonth.from(end);
        for (int i = COHORTS - 1; i >= 0; i--) {
            YearMonth month = last.minusMonths(i);
            LocalDateTime a = month.atDay(1).atStartOfDay();
            LocalDateTime b = month.plusMonths(1).atDay(1).atStartOfDay();
            Map<Long, LocalDateTime> firstStarts = learners.firstStartsBetween(a, b);
            List<Integer> retention = new ArrayList<>();
            for (int k = 1; k <= RETENTION_MONTHS; k++) {
                int monthsLater = k;
                List<Map.Entry<Long, LocalDateTime>> known = firstStarts.entrySet().stream()
                        .filter(entry -> !entry.getValue().plusMonths(monthsLater).isAfter(now)).toList();
                long kept = known.stream()
                        .filter(entry -> learners.activeAt(entry.getKey(), entry.getValue().plusMonths(monthsLater)))
                        .count();
                retention.add(rate(kept, known.size()));
            }
            cohorts.add(new Cohort(month.atDay(1), firstStarts.size(), retention));
        }
        return cohorts;
    }

    private static Grants grants(LocalDate from, LocalDate to, List<GrantRow> grants, Learners learners,
                                 LocalDateTime now) {
        LocalDateTime a = from.atStartOfDay();
        LocalDateTime b = to.plusDays(1).atStartOfDay();
        List<GrantRow> inPeriod = grants.stream().filter(grant -> within(grantedAt(grant), a, b)).toList();
        Map<Long, LocalDateTime> firstGrant = new HashMap<>();
        inPeriod.forEach(grant -> firstGrant.merge(grant.userId(), grantedAt(grant),
                (x, y) -> x.isBefore(y) ? x : y));
        long days = inPeriod.stream()
                .mapToLong(grant -> Math.max(0, Duration.between(grant.startDate(), grant.endDate()).toDays()))
                .sum();
        long boughtAfter = firstGrant.entrySet().stream()
                .filter(entry -> learners.startedAfter(entry.getKey(), entry.getValue())).count();
        return new Grants(inPeriod.size(), firstGrant.size(), days, boughtAfter,
                grants.stream().filter(grant -> isRunning(grant, now)).count());
    }

    private FreeLimit freeLimit(LocalDate from, LocalDate to, Map<PlanName, SubscriptionPlan> plans,
                                Learners learners) {
        SubscriptionPlan basic = plans.get(PlanName.BASIC);
        int limit = basic != null && basic.getAiPromptLimit() != null
                ? basic.getAiPromptLimit() : AiPlanLimits.DEFAULT_DAILY_AI_LIMIT;
        if (to.isBefore(from)) {
            return new FreeLimit(limit, 0, 0, 0, List.of());
        }
        List<AiLimitHitStore.Hit> hits = limitHitStore.findBetween(from, to);
        Map<LocalDate, List<AiLimitHitStore.Hit>> byDay = new TreeMap<>(
                hits.stream().collect(Collectors.groupingBy(AiLimitHitStore.Hit::day)));
        List<Day> days = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            List<AiLimitHitStore.Hit> ofDay = byDay.getOrDefault(day, List.of());
            days.add(new Day(day, ofDay.size(), ofDay.stream().mapToLong(AiLimitHitStore.Hit::hits).sum()));
        }
        Map<Long, LocalDate> firstHit = new HashMap<>();
        hits.forEach(hit -> firstHit.merge(hit.userId(), hit.day(), (x, y) -> x.isBefore(y) ? x : y));
        long boughtAfter = firstHit.entrySet().stream()
                .filter(entry -> learners.startedAfter(entry.getKey(), entry.getValue().atStartOfDay())).count();
        return new FreeLimit(limit, firstHit.size(), hits.stream().mapToLong(AiLimitHitStore.Hit::hits).sum(),
                boughtAfter, days);
    }

    private BigDecimal net(BigDecimal amount) {
        return amount.multiply(HUNDRED.subtract(BigDecimal.valueOf(storeFeePercent)))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static boolean isRunning(InsightRow row, LocalDateTime now) {
        return row.state().grantsAccess() && end(row).isAfter(now);
    }

    private static boolean isRunning(GrantRow grant, LocalDateTime now) {
        return grant.status() == SubscriptionStatus.ACTIVE && grant.endDate() != null && grant.endDate().isAfter(now);
    }

    private static LocalDateTime grantedAt(GrantRow grant) {
        return grant.createdAt() != null ? grant.createdAt() : grant.startDate();
    }

    static LocalDateTime start(InsightRow row) {
        return row.startDate() != null ? row.startDate() : row.createdAt();
    }

    static LocalDateTime end(InsightRow row) {
        if (row.endDate() != null) {
            return row.endDate();
        }
        return row.expiresAt() != null ? row.expiresAt() : start(row);
    }

    /** The last moment of [.., b) that has already happened. */
    private static LocalDateTime lastMoment(LocalDateTime b, LocalDateTime now) {
        return b.isAfter(now) ? now : b.minusSeconds(1);
    }

    private static boolean within(LocalDateTime time, LocalDateTime from, LocalDateTime to) {
        return time != null && !time.isBefore(from) && time.isBefore(to);
    }

    private static LocalDateTime earlier(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    private static long count(List<OrderRow> orders, StoreOrderKind kind) {
        return orders.stream().filter(order -> order.kind() == kind).count();
    }

    private static BigDecimal sum(List<OrderRow> orders) {
        return orders.stream().map(OrderRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static Integer rate(long part, long whole) {
        return whole == 0 ? null : (int) Math.round(part * 100.0 / whole);
    }

    /** One learner's time covered by a paid plan, and the plan held at its end. */
    record Span(LocalDateTime start, LocalDateTime end, PlanName plan) {
    }

    /** Every learner's paid spans, oldest first, purchases closer than {@link #GAP} merged. */
    static final class Learners {

        private final Map<Long, List<Span>> spans;

        private Learners(Map<Long, List<Span>> spans) {
            this.spans = spans;
        }

        static Learners of(List<InsightRow> rows) {
            Map<Long, List<InsightRow>> byLearner = rows.stream().collect(Collectors.groupingBy(InsightRow::userId));
            Map<Long, List<Span>> spans = new HashMap<>();
            byLearner.forEach((learner, purchases) -> {
                List<Span> merged = new ArrayList<>();
                purchases.stream()
                        .filter(row -> end(row).isAfter(start(row)))
                        .sorted(Comparator.comparing(SubscriptionInsightsService::start))
                        .forEach(row -> {
                            Span last = merged.isEmpty() ? null : merged.getLast();
                            if (last != null && !start(row).isAfter(last.end().plus(GAP))) {
                                boolean later = !end(row).isBefore(last.end());
                                merged.set(merged.size() - 1, new Span(last.start(),
                                        later ? end(row) : last.end(), later ? row.plan() : last.plan()));
                            } else {
                                merged.add(new Span(start(row), end(row), row.plan()));
                            }
                        });
                if (!merged.isEmpty()) {
                    spans.put(learner, merged);
                }
            });
            return new Learners(spans);
        }

        boolean everPaid(Long learner) {
            return spans.containsKey(learner);
        }

        long activeAt(LocalDateTime moment) {
            return spans.keySet().stream().filter(learner -> activeAt(learner, moment)).count();
        }

        boolean activeAt(Long learner, LocalDateTime moment) {
            return spans.getOrDefault(learner, List.of()).stream()
                    .anyMatch(span -> !span.start().isAfter(moment) && span.end().isAfter(moment));
        }

        /** Learners whose first paid span ({@code first}) or a later one (coming back) started in [from, to). */
        long started(LocalDateTime from, LocalDateTime to, boolean first) {
            long total = 0;
            for (List<Span> list : spans.values()) {
                for (int i = first ? 0 : 1; i < (first ? 1 : list.size()); i++) {
                    if (within(list.get(i).start(), from, to)) {
                        total++;
                        break;
                    }
                }
            }
            return total;
        }

        /** Spans that ended in [from, to) and before now, optionally only those ending on {@code plan}. */
        long lost(LocalDateTime from, LocalDateTime to, LocalDateTime now, PlanName plan) {
            return spans.values().stream().flatMap(List::stream)
                    .filter(span -> within(span.end(), from, to) && !span.end().isAfter(now))
                    .filter(span -> plan == null || span.plan() == plan)
                    .count();
        }

        Map<Long, LocalDateTime> firstStartsBetween(LocalDateTime from, LocalDateTime to) {
            Map<Long, LocalDateTime> starts = new HashMap<>();
            spans.forEach((learner, list) -> {
                LocalDateTime first = list.getFirst().start();
                if (within(first, from, to)) {
                    starts.put(learner, first);
                }
            });
            return starts;
        }

        boolean startedAfter(Long learner, LocalDateTime moment) {
            return spans.getOrDefault(learner, List.of()).stream().anyMatch(span -> !span.start().isBefore(moment));
        }
    }
}
