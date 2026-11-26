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

    @Test
    void theDailyAiLimitIsLiftedByPremium() {
        plans(plan(PlanName.BASIC, 10), plan(PlanName.PREMIUM, null));

        assertThat(planLimits.upgradeFor(PlanName.BASIC, AiPlanLimits.Limits::dailyAiLimit))
                .isEqualTo(PlanName.PREMIUM);
    }

    @Test
    void theUpgradeSkipsAPlanThatDoesNotRaiseTheLimit() {
        plans(scenarios(PlanName.BASIC, 3), scenarios(PlanName.PREMIUM, 3), scenarios(PlanName.PRO_MAX, 20));

        assertThat(planLimits.upgradeFor(PlanName.BASIC, AiPlanLimits.Limits::customScenarioLimit))
                .isEqualTo(PlanName.PRO_MAX);
    }

    @Test
    void thereIsNoUpgradeFromTheTopPlanOrFromUnlimited() {
        plans(scenarios(PlanName.PRO_MAX, 20), plan(PlanName.PREMIUM, null));

        assertThat(planLimits.upgradeFor(PlanName.PRO_MAX, AiPlanLimits.Limits::customScenarioLimit)).isNull();
        assertThat(planLimits.upgradeFor(PlanName.PREMIUM, AiPlanLimits.Limits::dailyAiLimit)).isNull();
    }

    @Test
    void aPlanMissingFromTheDbIsSkippedInsteadOfFailingTheLimitError() {
        plans(scenarios(PlanName.BASIC, 3), scenarios(PlanName.PRO_MAX, 20));
        when(planRepository.findByName(PlanName.PREMIUM)).thenReturn(Optional.empty());

        assertThat(planLimits.upgradeFor(PlanName.BASIC, AiPlanLimits.Limits::customScenarioLimit))
                .isEqualTo(PlanName.PRO_MAX);
    }

    private void plans(SubscriptionPlan... plans) {
        for (SubscriptionPlan plan : plans) {
            when(planRepository.findByName(plan.getName())).thenReturn(Optional.of(plan));
        }
    }

    private static SubscriptionPlan scenarios(PlanName name, int customScenarioLimit) {
        SubscriptionPlan plan = plan(name, name == PlanName.BASIC ? 10 : null);
        plan.setCustomScenarioLimit(customScenarioLimit);
        return plan;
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
