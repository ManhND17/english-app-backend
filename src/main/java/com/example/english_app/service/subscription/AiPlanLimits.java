package com.example.english_app.service.subscription;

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
     */
    public record Limits(PlanName plan, Integer dailyAiLimit, int customScenarioLimit, int customSessionTurnLimit) {
    }

    public Limits of(User user) {
        PlanName current = planAccessService.currentPlan(user.getId());
        SubscriptionPlan plan = planRepository.findByName(current)
                .orElseThrow(() -> new IllegalStateException(current + " plan not configured in DB"));

        Integer daily = plan.getName() != PlanName.BASIC
                ? null
                : valueOr(plan.getAiPromptLimit(), DEFAULT_DAILY_AI_LIMIT);
        return new Limits(plan.getName(), daily,
                valueOr(plan.getCustomScenarioLimit(), DEFAULT_CUSTOM_SCENARIO_LIMIT),
                valueOr(plan.getCustomSessionTurnLimit(), DEFAULT_CUSTOM_SESSION_TURN_LIMIT));
    }

    private static int valueOr(Integer value, int fallback) {
        return value != null ? value : fallback;
    }
}
