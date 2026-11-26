package com.example.english_app.service.subscription;

import java.util.Optional;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;

import lombok.RequiredArgsConstructor;

/** AI limits of the user's current plan (PlanAccessService.currentPlan). */
@Component
@RequiredArgsConstructor
public class AiPlanLimits {
    static final int DEFAULT_DAILY_AI_LIMIT = 10;
    static final int DEFAULT_CUSTOM_SCENARIO_LIMIT = 3;
    static final int DEFAULT_CUSTOM_SESSION_TURN_LIMIT = 10;

    private final PlanAccessService planAccessService;
    private final SubscriptionPlanRepository planRepository;

    /**
     * @param dailyAiLimit AI requests per day; {@code null} means unlimited (every paid plan)
     * @param tutorDailyLimit AI tutor questions per day; {@code null} means unlimited
     */
    public record Limits(PlanName plan, Integer dailyAiLimit, int customScenarioLimit, int customSessionTurnLimit,
            Integer tutorDailyLimit) {
    }

    public Limits of(User user) {
        return ofPlan(planAccessService.currentPlan(user.getId()));
    }

    public Limits ofPlan(PlanName name) {
        return find(name).orElseThrow(() -> new IllegalStateException(name + " plan not configured in DB"));
    }

    /**
     * The lowest plan above {@code current} that raises a limit, shown on the upgrade button of a limit error.
     * A plan missing from the DB is skipped, so building the limit error itself never fails.
     *
     * @param limit the limit of a plan; {@code null} means unlimited
     * @return {@code null} when no higher plan raises it
     */
    public PlanName upgradeFor(PlanName current, Function<Limits, Integer> limit) {
        Integer now = find(current).map(limit).orElse(null);
        if (now == null) {
            return null;
        }
        for (PlanName higher : PlanName.values()) {
            if (higher.ordinal() <= current.ordinal()) {
                continue;
            }
            Optional<Limits> plan = find(higher);
            if (plan.isEmpty()) {
                continue;
            }
            Integer then = limit.apply(plan.get());
            if (then == null || then > now) {
                return higher;
            }
        }
        return null;
    }

    private Optional<Limits> find(PlanName name) {
        return planRepository.findByName(name).map(AiPlanLimits::limitsOf);
    }

    /** The limits a plan really gives: stored values, with the defaults where none is set. */
    public static Limits limitsOf(SubscriptionPlan plan) {
        return new Limits(plan.getName(),
                plan.getName() != PlanName.BASIC ? null : valueOr(plan.getAiPromptLimit(), DEFAULT_DAILY_AI_LIMIT),
                valueOr(plan.getCustomScenarioLimit(), DEFAULT_CUSTOM_SCENARIO_LIMIT),
                valueOr(plan.getCustomSessionTurnLimit(), DEFAULT_CUSTOM_SESSION_TURN_LIMIT),
                plan.getTutorDailyLimit());
    }

    private static int valueOr(Integer value, int fallback) {
        return value != null ? value : fallback;
    }
}
