package com.example.english_app.service.subscription;

import com.example.english_app.dto.response.AiUsageResponse;
import com.example.english_app.dto.response.AiUsageResponse.FeatureUsage;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.tutor.TutorGuard;
import com.example.english_app.service.tutor.TutorUser;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanUsageServiceTest {

    private final AiPlanLimits planLimits = mock(AiPlanLimits.class);
    private final AiRateLimiterService aiUsage = mock(AiRateLimiterService.class);
    private final SpeakingScenarioRepository scenarios = mock(SpeakingScenarioRepository.class);
    private final TutorGuard tutor = mock(TutorGuard.class);
    private final PlanUsageService service = new PlanUsageService(planLimits, aiUsage, scenarios, tutor);
    private final User user = User.builder().id(7L).email("learner@example.test").build();

    @Test
    void featuresUseTheSameKeysAsLimitErrors() {
        when(planLimits.of(user)).thenReturn(new AiPlanLimits.Limits(PlanName.BASIC, 10, 3, 10, null));
        when(aiUsage.usedToday("learner@example.test")).thenReturn(12);
        when(scenarios.countByOwnerIdAndDeletedAtIsNull(7L)).thenReturn(1L);
        when(tutor.enabled()).thenReturn(true);
        when(tutor.quota(new TutorUser(7L, Role.STUDENT))).thenReturn(new TutorGuard.Quota(null, PlanName.BASIC, null));
        when(tutor.questionsToday(7L)).thenReturn(4);

        AiUsageResponse usage = service.usage(user);

        assertThat(usage.getRemainingToday()).isZero();
        assertThat(usage.getResetAt()).isEqualTo(LimitDetails.startOfTomorrow());
        assertThat(usage.getFeatures()).containsExactly(
                new FeatureUsage(LimitType.AI_DAILY, 10, 12, 0, LimitDetails.startOfTomorrow()),
                new FeatureUsage(LimitType.CUSTOM_SCENARIO, 3, 1, 2, null),
                new FeatureUsage(LimitType.TUTOR_DAILY, null, 4, null, LimitDetails.startOfTomorrow()));
    }

    @Test
    void aPaidPlanIsUnlimitedAndTheTutorIsLeftOutWhileOff() {
        when(planLimits.of(user)).thenReturn(new AiPlanLimits.Limits(PlanName.PREMIUM, null, 10, 20, null));
        when(tutor.enabled()).thenReturn(false);

        AiUsageResponse usage = service.usage(user);

        assertThat(usage.getFeatures()).extracting(FeatureUsage::feature)
                .containsExactly(LimitType.AI_DAILY, LimitType.CUSTOM_SCENARIO);
        assertThat(usage.getFeatures().getFirst().limit()).isNull();
        assertThat(usage.getFeatures().getFirst().remaining()).isNull();
    }
}
