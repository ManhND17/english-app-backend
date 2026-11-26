package com.example.english_app.service.subscription;

import com.example.english_app.dto.response.AiUsageResponse;
import com.example.english_app.dto.response.AiUsageResponse.FeatureUsage;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.tutor.TutorGuard;
import com.example.english_app.service.tutor.TutorUser;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the user's plan allows today and how much is used, so the app can show it before a limit error. */
@Service
@RequiredArgsConstructor
public class PlanUsageService {

    private final AiPlanLimits planLimits;
    private final AiRateLimiterService aiUsage;
    private final SpeakingScenarioRepository scenarios;
    private final TutorGuard tutor;

    @Transactional(readOnly = true)
    public AiUsageResponse usage(User user) {
        AiPlanLimits.Limits limits = planLimits.of(user);
        LocalDateTime resetAt = LimitDetails.startOfTomorrow();
        int used = aiUsage.usedToday(user.getEmail());
        long scenarioCount = scenarios.countByOwnerIdAndDeletedAtIsNull(user.getId());
        List<FeatureUsage> features = new ArrayList<>();
        features.add(FeatureUsage.of(LimitType.AI_DAILY, limits.dailyAiLimit(), used, resetAt));
        features.add(FeatureUsage.of(LimitType.CUSTOM_SCENARIO, limits.customScenarioLimit(), (int) scenarioCount,
                null));
        if (tutor.enabled()) {
            TutorUser asker = new TutorUser(user.getId(), user.getRole());
            features.add(FeatureUsage.of(LimitType.TUTOR_DAILY, tutor.quota(asker).dailyLimit(),
                    tutor.questionsToday(user.getId()), resetAt));
        }
        return AiUsageResponse.builder()
                .plan(limits.plan())
                .dailyLimit(limits.dailyAiLimit())
                .usedToday(used)
                .remainingToday(limits.dailyAiLimit() == null ? null : Math.max(0, limits.dailyAiLimit() - used))
                .customScenarioCount(scenarioCount)
                .customScenarioLimit(limits.customScenarioLimit())
                .customSessionTurnLimit(limits.customSessionTurnLimit())
                .resetAt(resetAt)
                .features(features)
                .build();
    }
}
