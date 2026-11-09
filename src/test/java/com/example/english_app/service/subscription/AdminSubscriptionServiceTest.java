package com.example.english_app.service.subscription;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.subscription.GrantSubscriptionRequest;
import com.example.english_app.dto.response.subscription.AdminSubscriptionResponse;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.subscription.UserSubscription;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.PaymentTransactionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.EnrollmentLifecycleService;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminSubscriptionServiceTest {

    private final UserSubscriptionRepository subscriptions = mock(UserSubscriptionRepository.class);
    private final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    private final StoreSubscriptionRepository stores = mock(StoreSubscriptionRepository.class);
    private final PaymentTransactionRepository payments = mock(PaymentTransactionRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private final EnrollmentLifecycleService enrollmentLifecycle = mock(EnrollmentLifecycleService.class);
    private final AdminSubscriptionService service =
            new AdminSubscriptionService(subscriptions, plans, stores, payments, users, outbox, enrollmentLifecycle);

    private final User learner = User.builder().id(7L).fullName("Lan").email("lan@example.com").role(Role.STUDENT).build();
    private final SubscriptionPlan premium = SubscriptionPlan.builder().id(2L).name(PlanName.PREMIUM)
            .price(new BigDecimal("99000")).durationDays(30).build();

    @Test
    void grantingAPlanTheLearnerAlreadyHoldsExtendsItFromItsEnd() {
        LocalDateTime currentEnd = LocalDateTime.now().plusDays(10);
        when(users.findById(7L)).thenReturn(Optional.of(learner));
        when(plans.findByName(PlanName.PREMIUM)).thenReturn(Optional.of(premium));
        when(subscriptions.findLatestActiveEnd(eq(7L), eq(PlanName.PREMIUM), any())).thenReturn(currentEnd);
        when(subscriptions.save(any())).thenAnswer(call -> call.getArgument(0));

        AdminSubscriptionResponse granted = service.grant(new GrantSubscriptionRequest(7L, PlanName.PREMIUM, null));

        assertThat(granted.startDate()).isEqualTo(currentEnd);
        assertThat(granted.endDate()).isEqualTo(currentEnd.plusDays(30));
        assertThat(granted.state()).isEqualTo("ACTIVE");
        assertThat(granted.source()).isEqualTo("ADMIN");
        verify(outbox).enqueue(eq(7L), any(), anyString(), anyString(), anyString(), any());
        verify(enrollmentLifecycle).notifyAdminsPlanActivated(eq(learner), eq(PlanName.PREMIUM), anyString());
    }

    @Test
    void basicIsNeverGranted() {
        assertThatThrownBy(() -> service.grant(new GrantSubscriptionRequest(7L, PlanName.BASIC, 30)))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
        verify(subscriptions, never()).save(any());
    }

    @Test
    void aGooglePlayPurchaseIsNotCancelledHere() {
        UserSubscription bought = running();
        when(subscriptions.findById(5L)).thenReturn(Optional.of(bought));
        when(stores.existsByUserSubscriptionId(5L)).thenReturn(true);

        assertThatThrownBy(() -> service.cancel(5L)).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SUBSCRIPTION_MANAGED_BY_STORE));
        assertThat(bought.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void cancellingEndsTheRunningPlanNow() {
        UserSubscription granted = running();
        when(subscriptions.findById(5L)).thenReturn(Optional.of(granted));
        when(payments.findPaidSubscriptionIds(List.of(5L))).thenReturn(List.of());

        AdminSubscriptionResponse cancelled = service.cancel(5L);

        assertThat(granted.getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(granted.getEndDate()).isBeforeOrEqualTo(LocalDateTime.now(AppTimeZone.ZONE).plusMinutes(1));
        assertThat(cancelled.state()).isEqualTo("CANCELLED");
        verify(enrollmentLifecycle).cancelIneligiblePendingForStudent(7L);
    }

    @Test
    void anActiveRowPastItsEndIsListedAsExpiredWithItsSource() {
        UserSubscription ended = running();
        ended.setEndDate(LocalDateTime.now().minusDays(1));
        when(subscriptions.searchForAdmin(any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(ended), PageRequest.of(0, 20), 1));
        when(stores.findLinkedUserSubscriptionIds(List.of(5L))).thenReturn(List.of(5L));

        AdminSubscriptionResponse row = service.list(null, null, null, PageRequest.of(0, 20)).getContent().getFirst();

        assertThat(row.state()).isEqualTo("EXPIRED");
        assertThat(row.source()).isEqualTo("GOOGLE_PLAY");
    }

    private UserSubscription running() {
        return UserSubscription.builder().id(5L).user(learner).plan(premium).status(SubscriptionStatus.ACTIVE)
                .startDate(LocalDateTime.now().minusDays(3)).endDate(LocalDateTime.now().plusDays(27)).build();
    }
}
