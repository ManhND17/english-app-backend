package com.example.english_app.service.speaking;

import com.example.english_app.annotation.RateLimitedAi;
import com.example.english_app.aspect.RateLimitAspect;
import com.example.english_app.controller.speaking.MySpeakingScenarioController;
import com.example.english_app.controller.speaking.SpeakingSessionController;
import com.example.english_app.dto.request.ScenarioSuggestRequest;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.AiLimitHitStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.subscription.AiPlanLimits;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SpeakingQuotaAspectTest {
    @AfterEach void clearAuth() { SecurityContextHolder.clearContext(); }

    @Test void committedDuplicateBypassesQuotaEvenWhenNoUsageIsAvailable() throws Throwable {
        var limiter = mock(AiRateLimiterService.class);
        var users = mock(UserRepository.class);
        var plans = mock(AiPlanLimits.class);
        var request = mock(HttpServletRequest.class);
        var identity = mock(SpeakingQuotaIdentity.class);
        var aspect = new RateLimitAspect(limiter, users, plans, request, identity,
                mock(AiLimitHitStore.class));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("fake@example.test", "", List.of()));
        when(users.findByEmail("fake@example.test")).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(request.getHeader("Idempotency-Key")).thenReturn("logical-key");
        when(request.getRequestURI()).thenReturn("/api/v1/speaking-session/start");
        when(identity.committed(7L, "/api/v1/speaking-session/start", "logical-key")).thenReturn(true);
        RateLimitedAi annotation = SpeakingSessionController.class.getMethod("start", String.class,
                com.example.english_app.dto.request.StartSessionRequest.class).getAnnotation(RateLimitedAi.class);
        aspect.checkRateLimit(mock(ProceedingJoinPoint.class), annotation);
        verifyNoInteractions(limiter, plans);
    }

    @Test void aTurnTheServerFailedToServeIsGivenBackButAWrongRequestIsNot() throws Throwable {
        var limiter = mock(AiRateLimiterService.class);
        var users = mock(UserRepository.class);
        var plans = mock(AiPlanLimits.class);
        var aspect = new RateLimitAspect(limiter, users, plans, mock(HttpServletRequest.class),
                mock(SpeakingQuotaIdentity.class), mock(AiLimitHitStore.class));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("learner@example.test", "", List.of()));
        User user = User.builder().id(7L).build();
        when(users.findByEmail("learner@example.test")).thenReturn(Optional.of(user));
        when(plans.of(user)).thenReturn(new AiPlanLimits.Limits(PlanName.BASIC, 10, 3, 10, null));
        when(limiter.checkAndIncrementUsage("learner@example.test", 10)).thenReturn(true);
        RateLimitedAi annotation = MySpeakingScenarioController.class
                .getMethod("suggest", ScenarioSuggestRequest.class).getAnnotation(RateLimitedAi.class);
        var failing = mock(org.aspectj.lang.ProceedingJoinPoint.class);

        when(failing.proceed()).thenThrow(ErrorCode.VALIDATION_FAILED.toException());
        assertThatThrownBy(() -> aspect.checkRateLimit(failing, annotation)).isInstanceOf(AppException.class);
        verify(limiter, never()).refund(any());

        doThrow(new IllegalStateException("AI timed out")).when(failing).proceed();
        assertThatThrownBy(() -> aspect.checkRateLimit(failing, annotation)).isInstanceOf(IllegalStateException.class);
        verify(limiter).refund("learner@example.test");
    }

    @Test void theQuotaErrorTellsTheLimitTheResetAndTheUpgrade() throws Exception {
        var limiter = mock(AiRateLimiterService.class);
        var users = mock(UserRepository.class);
        var plans = mock(AiPlanLimits.class);
        var aspect = new RateLimitAspect(limiter, users, plans, mock(HttpServletRequest.class),
                mock(SpeakingQuotaIdentity.class), mock(AiLimitHitStore.class));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("learner@example.test", "", List.of()));
        User user = User.builder().id(7L).build();
        when(users.findByEmail("learner@example.test")).thenReturn(Optional.of(user));
        when(plans.of(user)).thenReturn(new AiPlanLimits.Limits(PlanName.BASIC, 10, 3, 10, null));
        when(plans.upgradeFor(eq(PlanName.BASIC), any())).thenReturn(PlanName.PREMIUM);
        when(limiter.checkAndIncrementUsage("learner@example.test", 10)).thenReturn(false);
        RateLimitedAi annotation = MySpeakingScenarioController.class
                .getMethod("suggest", ScenarioSuggestRequest.class).getAnnotation(RateLimitedAi.class);

        assertThatThrownBy(() -> aspect.checkRateLimit(mock(ProceedingJoinPoint.class), annotation))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.QUOTA_EXCEEDED);
                    assertThat(e.getData()).isEqualTo(new LimitDetails(LimitType.AI_DAILY, PlanName.BASIC, 10, 10,
                            LimitDetails.startOfTomorrow(), PlanName.PREMIUM));
                });
    }
}
