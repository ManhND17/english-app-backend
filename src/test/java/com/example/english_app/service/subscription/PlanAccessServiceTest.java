package com.example.english_app.service.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanAccessServiceTest {

    @Mock
    private UserSubscriptionRepository userSubscriptionRepository;

    @InjectMocks
    private PlanAccessService planAccessService;

    @Test
    void currentPlanIsTheHighestActiveOne() {
        when(userSubscriptionRepository.findActivePlanNames(eq(7L), eq(SubscriptionStatus.ACTIVE), any(LocalDateTime.class)))
                .thenReturn(List.of(PlanName.PRO_MAX, PlanName.PREMIUM));

        assertThat(planAccessService.currentPlan(7L)).isEqualTo(PlanName.PRO_MAX);
    }

    @Test
    void noActiveSubscriptionMeansBasic() {
        when(userSubscriptionRepository.findActivePlanNames(eq(7L), eq(SubscriptionStatus.ACTIVE), any(LocalDateTime.class)))
                .thenReturn(List.of());

        assertThat(planAccessService.currentPlan(7L)).isEqualTo(PlanName.BASIC);
    }

    @Test
    void higherPlansCoverLowerOnes() {
        assertThat(PlanName.PRO_MAX.covers(PlanName.BASIC)).isTrue();
        assertThat(PlanName.PRO_MAX.covers(PlanName.PREMIUM)).isTrue();
        assertThat(PlanName.PREMIUM.covers(PlanName.PRO_MAX)).isFalse();
        assertThat(PlanName.BASIC.covers(PlanName.BASIC)).isTrue();
        assertThat(PlanAccessService.plansCovering(PlanName.PREMIUM)).containsExactly(PlanName.PREMIUM, PlanName.PRO_MAX);
    }
}
