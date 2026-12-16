package com.example.english_app.service.subscription;

import com.example.english_app.config.AppStoreProperties;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class PlanAccessServiceTest {

    @Mock
    private UserSubscriptionRepository userSubscriptionRepository;

    @Mock
    private StoreSubscriptionRepository storeSubscriptions;
    @Mock
    private AppStoreProperties appStore;

    @InjectMocks
    private PlanAccessService planAccessService;

    @Test
    void sandboxRequiresAnEnabledServerVerifiedOwnerAndLiveAccess() {
        when(appStore.isEnabled()).thenReturn(true);
        when(appStore.isAllowSandbox()).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            Jwt jwt = Jwt.withTokenValue("test").header("alg", "RS256").subject("tester").claim("userId", 7L).build();
            SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
            assertThat(planAccessService.currentPlan(7L)).isEqualTo(PlanName.BASIC);
            request.addHeader("X-NexLingo-Apple-Environment", "SANDBOX");
            assertThat(planAccessService.currentPlan(8L)).isEqualTo(PlanName.BASIC);
            verifyNoInteractions(storeSubscriptions);
            when(storeSubscriptions.findAppleTestPlans(eq(7L), any(LocalDateTime.class),
                    eq(List.of(StoreSubscriptionState.ACTIVE, StoreSubscriptionState.IN_GRACE_PERIOD,
                            StoreSubscriptionState.CANCELED))))
                    .thenReturn(List.of(PlanName.PREMIUM, PlanName.PRO_MAX)).thenReturn(List.of());
            assertThat(planAccessService.currentPlan(7L)).isEqualTo(PlanName.PRO_MAX);
            assertThat(planAccessService.currentPlan(7L)).isEqualTo(PlanName.BASIC);
        } finally {
            RequestContextHolder.resetRequestAttributes();
            SecurityContextHolder.clearContext();
        }
    }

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
