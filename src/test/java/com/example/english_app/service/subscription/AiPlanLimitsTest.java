package com.example.english_app.service.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiPlanLimitsTest {

    @Mock
    private PlanAccessService planAccessService;

    @Mock
    private SubscriptionPlanRepository planRepository;

    @InjectMocks
    private AiPlanLimits planLimits;

    private final User user = User.builder().id(1L).build();

    @Test
    void proMaxHasUnlimitedAiLikePremium() {
        activePlan(PlanName.PRO_MAX, null);

        AiPlanLimits.Limits limits = planLimits.of(user);

        assertThat(limits.plan()).isEqualTo(PlanName.PRO_MAX);
        assertThat(limits.dailyAiLimit()).isNull();
    }

    @Test
    void premiumStaysUnlimited() {
        activePlan(PlanName.PREMIUM, null);

        assertThat(planLimits.of(user).dailyAiLimit()).isNull();
    }

    @Test
    void basicKeepsItsDailyLimit() {
        activePlan(PlanName.BASIC, 5);

        AiPlanLimits.Limits limits = planLimits.of(user);

        assertThat(limits.plan()).isEqualTo(PlanName.BASIC);
        assertThat(limits.dailyAiLimit()).isEqualTo(5);
    }

    private void activePlan(PlanName name, Integer aiPromptLimit) {
        when(planAccessService.currentPlan(1L)).thenReturn(name);
        when(planRepository.findByName(name)).thenReturn(Optional.of(plan(name, aiPromptLimit)));
    }

    private static SubscriptionPlan plan(PlanName name, Integer aiPromptLimit) {
        return SubscriptionPlan.builder()
                .name(name)
                .price(BigDecimal.ZERO)
                .durationDays(30)
                .aiPromptLimit(aiPromptLimit)
                .build();
    }
}
