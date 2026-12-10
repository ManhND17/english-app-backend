package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Random;

/**
 * Google Play subscriptions of simulated learners, shaped like the ones the Play webhook records: a store subscription,
 * one order per billing period (NEW, then RENEWAL with the ..n order-id suffix), occasional refunds, and the
 * entitlement row in user_subscriptions.
 */
@Component
@RequiredArgsConstructor
class DemoBillingSeeder {

    record Buyer(long userId, LocalDate from, CefrLevel level) {
    }

    record Result(int subscriptions, int orders) {
    }

    private record Plan(long id, String name, BigDecimal price, int durationDays, String productId) {
    }

    private static final double MONTHLY_CHURN = 0.14;
    private static final double REFUND_RATE = 0.03;
    private static final String TOKEN_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    private List<Plan> paidPlans() {
        return jdbc.query("""
                SELECT id, name, price, duration_days, COALESCE(google_product_id, lower(name)) AS product_id
                FROM subscription_plans WHERE price > 0 ORDER BY price
                """, (rs, i) -> new Plan(rs.getLong("id"), rs.getString("name"), rs.getBigDecimal("price"),
                rs.getInt("duration_days"), rs.getString("product_id")));
    }

    /** One subscriber on the top plan who is paying today: renewed every period, never refunded or cancelled. */
    Result seedActive(Buyer buyer, Random random) {
        List<Plan> plans = paidPlans();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime start = buyer.from().atTime(LocalTime.of(9, 30));
        if (plans.isEmpty() || !start.isBefore(now)) return new Result(0, 0);
        int orders = transactions.execute(status -> subscribe(buyer.userId(), plans.getLast(), start, "REGULAR",
                orderId(random), false, now, random, true));
        return new Result(1, orders);
    }

    Result seed(List<Buyer> buyers, Random random) {
        List<Plan> plans = paidPlans();
        if (plans.isEmpty()) return new Result(0, 0);
        LocalDateTime now = LocalDateTime.now(clock);
        int orders = 0;
        boolean graceShown = false;
        for (Buyer buyer : buyers) {
            // Advanced learners are the ones who buy the top plan for its advanced courses.
            double topShare = buyer.level().ordinal() >= CefrLevel.B1.ordinal() ? 0.45 : 0.15;
            Plan plan = plans.size() > 1 && random.nextDouble() < topShare ? plans.getLast() : plans.getFirst();
            LocalDateTime start = buyer.from().atTime(LocalTime.of(8, 0)).plusMinutes(random.nextInt(14 * 60));
            if (!start.isBefore(now)) continue;
            String offer = random.nextDouble() < 0.12 ? "FREE_TRIAL" : random.nextDouble() < 0.1 ? "DISCOUNT_OFFER" : "REGULAR";
            String baseOrderId = orderId(random);
            boolean grace = !graceShown && random.nextDouble() < 0.05;
            orders += transactions.execute(status -> subscribe(buyer.userId(), plan, start, offer, baseOrderId, grace, now,
                    random, false));
            graceShown |= grace;
        }
        return new Result(buyers.size(), orders);
    }

    private int subscribe(long userId, Plan plan, LocalDateTime start, String offer, String baseOrderId, boolean grace,
                          LocalDateTime now, Random random, boolean keepActive) {
        Long storeSubscriptionId = jdbc.queryForObject("""
                INSERT INTO store_subscriptions (user_id, plan_id, store, product_id, store_reference, state,
                    auto_renewing, environment, acknowledged, created_at, updated_at)
                VALUES (?, ?, 'GOOGLE', ?, ?, 'ACTIVE', TRUE, 'PRODUCTION', TRUE, ?, ?)
                RETURNING id
                """, Long.class, userId, plan.id(), plan.productId(), purchaseToken(random), Timestamp.valueOf(start),
                Timestamp.valueOf(start));
        LocalDateTime periodStart = start;
        int period = 0;
        boolean cancelled = false;
        String lastOrderId = baseOrderId;
        while (true) {
            LocalDateTime periodEnd = periodStart.plusDays(plan.durationDays());
            lastOrderId = period == 0 ? baseOrderId : baseOrderId + ".." + (period - 1);
            BigDecimal amount = period == 0 ? firstAmount(plan.price(), offer) : plan.price();
            boolean refunded = !keepActive && amount.signum() > 0 && random.nextDouble() < REFUND_RATE;
            jdbc.update("""
                    INSERT INTO store_orders (store_subscription_id, user_id, plan_id, order_id, kind, amount, environment,
                        purchased_at, refunded_at, offer_type)
                    VALUES (?, ?, ?, ?, ?, ?, 'PRODUCTION', ?, ?, ?)
                    """, storeSubscriptionId, userId, plan.id(), lastOrderId, period == 0 ? "NEW" : "RENEWAL", amount,
                    Timestamp.valueOf(periodStart),
                    refunded ? Timestamp.valueOf(periodStart.plusHours(6 + random.nextInt(40))) : null,
                    period == 0 ? offer : "REGULAR");
            period++;
            if (refunded || periodEnd.isAfter(now)) {
                cancelled = !keepActive && (refunded || random.nextDouble() < MONTHLY_CHURN / 2);
                return finish(userId, plan, storeSubscriptionId, start, refunded ? periodStart : periodEnd, lastOrderId,
                        cancelled, grace && !cancelled, now, period);
            }
            if (!keepActive && random.nextDouble() < MONTHLY_CHURN) {
                return finish(userId, plan, storeSubscriptionId, start, periodEnd, lastOrderId, true, false, now, period);
            }
            periodStart = periodEnd;
        }
    }

    private int finish(long userId, Plan plan, long storeSubscriptionId, LocalDateTime start, LocalDateTime expiresAt,
                       String lastOrderId, boolean cancelled, boolean grace, LocalDateTime now, int orders) {
        boolean live = expiresAt.isAfter(now);
        String state = grace ? "IN_GRACE_PERIOD" : !live ? "EXPIRED" : cancelled ? "CANCELED" : "ACTIVE";
        Long userSubscriptionId = jdbc.queryForObject("""
                INSERT INTO user_subscriptions (user_id, plan_id, start_date, end_date, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, Long.class, userId, plan.id(), Timestamp.valueOf(start), Timestamp.valueOf(expiresAt),
                live ? "ACTIVE" : "EXPIRED", Timestamp.valueOf(start), Timestamp.valueOf(live ? now : expiresAt));
        jdbc.update("""
                UPDATE store_subscriptions SET user_subscription_id = ?, latest_order_id = ?, state = ?, auto_renewing = ?,
                    expires_at = ?, updated_at = ?
                WHERE id = ?
                """, userSubscriptionId, lastOrderId, state, live && !cancelled, Timestamp.valueOf(expiresAt),
                Timestamp.valueOf(live ? now : expiresAt), storeSubscriptionId);
        return orders;
    }

    private static BigDecimal firstAmount(BigDecimal price, String offer) {
        return switch (offer) {
            case "FREE_TRIAL" -> BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            case "DISCOUNT_OFFER" -> price.multiply(new BigDecimal("0.7")).setScale(2, RoundingMode.HALF_UP);
            default -> price;
        };
    }

    /** Google Play order ids look like GPA.3312-4410-2295-71830. */
    private static String orderId(Random random) {
        return String.format("GPA.33%02d-%04d-%04d-%05d", random.nextInt(100), random.nextInt(10_000),
                random.nextInt(10_000), random.nextInt(100_000));
    }

    private static String purchaseToken(Random random) {
        StringBuilder token = new StringBuilder();
        for (int i = 0; i < 120; i++) {
            token.append(i > 0 && i % 24 == 0 ? '.' : TOKEN_ALPHABET.charAt(random.nextInt(TOKEN_ALPHABET.length())));
        }
        return token.toString();
    }
}
