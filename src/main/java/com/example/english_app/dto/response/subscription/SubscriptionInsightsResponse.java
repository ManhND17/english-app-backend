package com.example.english_app.dto.response.subscription;

import com.example.english_app.entity.enums.PlanName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * What the admin needs to decide on paid plans, from Google Play purchases only (plans granted by hand are counted
 * apart, older online payments not at all). Rates are whole percents, null when there is nothing to divide by.
 *
 * @param storeFeePercent Google's fee, taken off the gross revenue to give the net
 * @param current         the chosen days [from, to]
 * @param previous        the same number of days just before
 * @param now             today's picture, independent of the chosen days
 * @param months          the last 12 months up to the month of {@code to}
 * @param cohorts         learners grouped by the month of their first purchase, the last 6 months
 */
public record SubscriptionInsightsResponse(
        LocalDate from,
        LocalDate to,
        LocalDate previousFrom,
        LocalDate previousTo,
        boolean includeSandbox,
        int storeFeePercent,
        Period current,
        Period previous,
        Snapshot now,
        Actions actions,
        List<Month> months,
        List<PlanStats> plans,
        List<Cohort> cohorts,
        Grants grants,
        FreeLimit freeLimit) {

    /**
     * @param refunded      amount of orders refunded during the period, whenever they were paid
     * @param netRevenue    (gross − refunded) less the store fee
     * @param lostLearners  paying learners whose plan ended in the period without being renewed
     * @param renewalRate   renewals ÷ (renewals + lost): of the plans that came due, how many were renewed
     * @param conversionRate of the students who signed up in the period, the share who have bought a plan since
     * @param activeAtEnd   learners paying at the end of the period (or now, if it has not ended)
     */
    public record Period(
            BigDecimal grossRevenue,
            BigDecimal refunded,
            BigDecimal netRevenue,
            long orders,
            long renewals,
            long upgrades,
            long downgrades,
            long refunds,
            long newLearners,
            long returningLearners,
            long lostLearners,
            Integer renewalRate,
            long signups,
            long signupsConverted,
            Integer conversionRate,
            long activeAtEnd) {
    }

    /**
     * @param monthlyRecurring every running purchase's price brought to 30 days, summed
     * @param autoRenewRate    of the running purchases, the share Google will renew
     */
    public record Snapshot(
            long activeLearners,
            Map<PlanName, Long> activeByPlan,
            BigDecimal monthlyRecurring,
            long activeSubscriptions,
            long autoRenewing,
            Integer autoRenewRate) {
    }

    /**
     * Counters behind the admin list's quick filters.
     *
     * @param noRenew        running, but the learner turned renewal off: it will end
     * @param paymentIssue   Google could not charge the renewal (grace period or on hold)
     * @param unacknowledged paid but not acknowledged: Google refunds it after 3 days, so this should stay 0
     * @param adminEnding    plans granted by hand ending within {@code endingSoonDays}
     * @param inactivePaid   paying learners with no study in the last {@code inactiveDays} days
     */
    public record Actions(
            long noRenew,
            long noRenewEndingSoon,
            long paymentIssue,
            long unacknowledged,
            long adminEnding,
            long inactivePaid,
            int endingSoonDays,
            int inactiveDays) {
    }

    /** @param month first day of the month */
    public record Month(
            LocalDate month,
            long newLearners,
            long returningLearners,
            long lostLearners,
            long renewals,
            long upgrades,
            long downgrades,
            long refunds,
            BigDecimal grossRevenue,
            long activeAtEnd) {
    }

    /**
     * @param studyingRate of its learners paying now, the share who studied in the last 7 days
     * @param openCourses  courses enrolling or running that require this plan
     * @param averageDays  average length of one purchase of this plan, renewals included
     */
    public record PlanStats(
            PlanName plan,
            BigDecimal price,
            int durationDays,
            long activeLearners,
            BigDecimal grossRevenue,
            long orders,
            Integer renewalRate,
            Integer studyingRate,
            long openCourses,
            Integer averageDays) {
    }

    /** @param retention share still paying 1, 2 and 3 months after their first purchase; null until it can be known */
    public record Cohort(LocalDate month, long learners, List<Integer> retention) {
    }

    /**
     * Plans granted by hand during the period.
     *
     * @param boughtAfter learners who bought a plan on Google Play after being granted one
     * @param activeNow   plans granted by hand running today
     */
    public record Grants(long grants, long learners, long days, long boughtAfter, long activeNow) {
    }

    /**
     * Free learners refused by the daily AI limit during the period.
     *
     * @param boughtAfter of those learners, how many bought a plan after first hitting the limit
     */
    public record FreeLimit(int dailyLimit, long learners, long hits, long boughtAfter, List<Day> days) {
    }

    public record Day(LocalDate day, long learners, long hits) {
    }
}
