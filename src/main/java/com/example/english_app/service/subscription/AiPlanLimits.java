package com.example.english_app.service.subscription;

import java.time.LocalDateTime;

import org.springframework.stereotype.Component;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.subscription.UserSubscription;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;

import lombok.RequiredArgsConstructor;

/** AI limits of a user's current plan: an active subscription, otherwise BASIC. */
@Component
@RequiredArgsConstructor
public class AiPlanLimits {
    static final int DEFAULT_DAILY_AI_LIMIT = 10;
    static final int DEFAULT_CUSTOM_SCENARIO_LIMIT = 3;
    static final int DEFAULT_CUSTOM_SESSION_TURN_LIMIT = 10;

    private final UserSubscriptionRepository userSubscriptionRepository;
    private final SubscriptionPlanRepository planRepository;

    /**
     * @param dailyAiLimit AI requests per day; {@code null} means unlimited (every paid plan)
     */
    public record Limits(PlanName plan, Integer dailyAiLimit, int customScenarioLimit, int customSessionTurnLimit) {
    }

    public Limits of(User user) {
        SubscriptionPlan plan = userSubscriptionRepository
                .findFirstByUserAndStatusAndEndDateAfterOrderByEndDateDesc(
                        user, SubscriptionStatus.ACTIVE, LocalDateTime.now())
                .map(UserSubscription::getPlan)
                .orElseGet(() -> planRepository.findByName(PlanName.BASIC)
                        .orElseThrow(() -> new IllegalStateException("Basic plan not configured in DB")));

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
