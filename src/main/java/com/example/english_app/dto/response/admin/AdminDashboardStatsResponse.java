package com.example.english_app.dto.response.admin;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StatsGranularity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Figures of a period for the admin dashboard, compared with the period of the same length right before it.
 * Revenue counts production Google Play orders: an order belongs to the day it was paid, a refund to the day it was
 * refunded. Net revenue is gross minus refunds, after the store's fee.
 *
 * @param buckets one per day, week (Monday first) or month, clipped to [from, to]; empty ones included
 */
public record AdminDashboardStatsResponse(
        LocalDate from,
        LocalDate to,
        LocalDate previousFrom,
        LocalDate previousTo,
        StatsGranularity granularity,
        int storeFeePercent,
        Totals current,
        Totals previous,
        List<Bucket> buckets,
        List<PlanRevenue> revenueByPlan) {

    /**
     * @param signups        accounts created, every role
     * @param activeLearners distinct learners who studied at least once in the period
     */
    public record Totals(long signups, long newStudents, long activeLearners, long orders, BigDecimal grossRevenue,
                         long refunds, BigDecimal refunded, BigDecimal netRevenue) {
    }

    /** @param activeLearners distinct learners who studied in this bucket; buckets do not add up to the total */
    public record Bucket(LocalDate from, LocalDate to, long signups, long newStudents, long activeLearners,
                         long orders, BigDecimal grossRevenue, BigDecimal refunded) {
    }

    public record PlanRevenue(PlanName plan, long orders, BigDecimal grossRevenue) {
    }
}
