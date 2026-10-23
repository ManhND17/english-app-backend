package com.example.english_app.dto.response.subscription;

import com.example.english_app.entity.enums.PlanName;

import java.util.Map;

/**
 * Subscription counters for the admin page.
 *
 * @param activeLearners     learners holding a paid plan right now
 * @param activeByPlan       learners holding each paid plan right now (every paid plan present, 0 if none)
 * @param endingSoon         running subscriptions that end within {@code endingSoonDays} days
 * @param startedThisMonth   subscriptions started since the first day of this month
 */
public record AdminSubscriptionSummaryResponse(
        long activeLearners,
        Map<PlanName, Long> activeByPlan,
        long endingSoon,
        int endingSoonDays,
        long startedThisMonth) {
}
