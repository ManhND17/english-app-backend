package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreOrderKind;
import com.example.english_app.entity.enums.StoreOrderOfferType;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.StoreOrder;
import com.example.english_app.entity.subscription.StoreSubscription;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.subscription.UserSubscription;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.StoreNotificationRepository;
import com.example.english_app.repository.subscription.StoreOrderRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoreSubscriptionSyncTest {

    private static final String TOKEN = "token-1";

    @Mock
    private StoreSubscriptionRepository storeSubscriptionRepository;
    @Mock
    private StoreNotificationRepository storeNotificationRepository;
    @Mock
    private StoreOrderRepository storeOrderRepository;
    @Mock
    private UserSubscriptionRepository userSubscriptionRepository;
    @Mock
    private SubscriptionPlanRepository planRepository;
    @Mock
    private UserRepository userRepository;

    @org.mockito.Mock private com.example.english_app.service.notification.NotificationOutboxService notificationOutboxService;
    @org.mockito.Mock private com.example.english_app.service.course.EnrollmentLifecycleService enrollmentLifecycleService;
    @InjectMocks
    private StoreSubscriptionSync sync;

    private User user;
    private SubscriptionPlan proMax;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).build();
        proMax = SubscriptionPlan.builder().id(3L).name(PlanName.PRO_MAX).price(BigDecimal.TEN).durationDays(30)
                .googleProductId("pro_max").build();
        when(planRepository.findByGoogleProductId("pro_max")).thenReturn(Optional.of(proMax));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(any(), any()))
                .thenReturn(Optional.empty());
        when(storeSubscriptionRepository.save(any(StoreSubscription.class))).thenAnswer(call -> call.getArgument(0));
        when(userSubscriptionRepository.save(any(UserSubscription.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void activePurchaseGrantsPlanUntilGoogleExpiry() {
        Instant expiry = Instant.now().plus(30, ChronoUnit.DAYS);

        StoreSubscriptionSnapshot snapshot = sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", expiry, false, null), false);

        assertThat(snapshot.plan()).isEqualTo(PlanName.PRO_MAX);
        assertThat(snapshot.state()).isEqualTo(StoreSubscriptionState.ACTIVE);
        assertThat(snapshot.environment()).isEqualTo(StoreEnvironment.PRODUCTION);
        assertThat(snapshot.needsAcknowledgement()).isTrue();
        UserSubscription entitlement = savedStoreSubscription().getUserSubscription();
        assertThat(entitlement.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(entitlement.getPlan()).isSameAs(proMax);
        assertThat(entitlement.getEndDate()).isAfter(LocalDateTime.now().plusDays(29));
        org.mockito.Mockito.verify(notificationOutboxService).enqueue(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq("Gói của bạn đã được kích hoạt"), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(enrollmentLifecycleService).notifyAdminsPlanActivated(
                org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.eq(PlanName.PRO_MAX), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void canceledAutoRenewKeepsAccessUntilExpiry() {
        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_CANCELED", Instant.now().plus(5, ChronoUnit.DAYS), true, null), false);

        assertThat(savedStoreSubscription().getUserSubscription().getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void onHoldRemovesAccess() {
        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ON_HOLD", Instant.now().minus(1, ChronoUnit.DAYS), true, null), false);

        StoreSubscription saved = savedStoreSubscription();
        assertThat(saved.getState()).isEqualTo(StoreSubscriptionState.ON_HOLD);
        assertThat(saved.getUserSubscription().getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    void pendingPurchaseIsNotEntitledNorAcknowledged() {
        StoreSubscriptionSnapshot snapshot = sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_PENDING", null, false, null), false);

        assertThat(snapshot.needsAcknowledgement()).isFalse();
        assertThat(savedStoreSubscription().getUserSubscription().getStatus())
                .isEqualTo(SubscriptionStatus.PENDING_PAYMENT);
    }

    @Test
    void revokedEndsAccessNowEvenIfGoogleStillReportsActive() {
        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(20, ChronoUnit.DAYS), true, null), true);

        StoreSubscription saved = savedStoreSubscription();
        assertThat(saved.getState()).isEqualTo(StoreSubscriptionState.REVOKED);
        assertThat(saved.getUserSubscription().getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(saved.getUserSubscription().getEndDate()).isBeforeOrEqualTo(LocalDateTime.now());
        org.mockito.Mockito.verify(enrollmentLifecycleService).cancelIneligiblePendingForStudent(1L);
    }

    @Test
    void tokenBoundToAnotherUserIsRejected() {
        User other = User.builder().id(2L).build();
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, TOKEN))
                .thenReturn(Optional.of(StoreSubscription.builder().user(other).storeReference(TOKEN).build()));

        assertThatThrownBy(() -> sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(1, ChronoUnit.DAYS), true, null), false))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
    }

    @Test
    void upgradeReplacesTheLinkedTokenAndEndsItsEntitlement() {
        UserSubscription oldEntitlement = UserSubscription.builder().user(user).plan(proMax)
                .status(SubscriptionStatus.ACTIVE).endDate(LocalDateTime.now().plusDays(10)).build();
        StoreSubscription old = StoreSubscription.builder().user(user).plan(proMax).storeReference("old-token")
                .state(StoreSubscriptionState.ACTIVE).expiresAt(LocalDateTime.now().plusDays(10))
                .userSubscription(oldEntitlement).build();
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, "old-token"))
                .thenReturn(Optional.of(old));

        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(30, ChronoUnit.DAYS), false, "old-token"),
                false);

        assertThat(old.getState()).isEqualTo(StoreSubscriptionState.REPLACED);
        assertThat(oldEntitlement.getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
    }

    @Test
    void aFirstPaidPurchaseIsRecordedAsANewOrderAtThePlanPrice() {
        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(30, ChronoUnit.DAYS), true, null), false);

        StoreOrder order = savedOrder();
        assertThat(order.getOrderId()).isEqualTo("GPA.1234");
        assertThat(order.getKind()).isEqualTo(StoreOrderKind.NEW);
        assertThat(order.getAmount()).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(order.getEnvironment()).isEqualTo(StoreEnvironment.PRODUCTION);
    }

    @Test
    void aNewOrderIdOnAKnownTokenIsARenewalAndTheSameOneIsNotRecordedTwice() {
        StoreSubscription known = StoreSubscription.builder().id(9L).user(user).plan(proMax).storeReference(TOKEN)
                .latestOrderId("GPA.1234").state(StoreSubscriptionState.ACTIVE).build();
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, TOKEN))
                .thenReturn(Optional.of(known));
        when(storeOrderRepository.existsByOrderId("GPA.1234")).thenReturn(true);

        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(30, ChronoUnit.DAYS), true, null), false);
        verify(storeOrderRepository, never()).save(any());

        sync.applyGoogle(1L, TOKEN, purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(60, ChronoUnit.DAYS),
                true, null, "GPA.1234..0"), false);
        assertThat(savedOrder().getKind()).isEqualTo(StoreOrderKind.RENEWAL);
    }

    @Test
    void aPendingPurchaseIsNotAnOrder() {
        sync.applyGoogle(1L, TOKEN, purchase("SUBSCRIPTION_STATE_PENDING", null, false, null), false);

        verify(storeOrderRepository, never()).save(any());
    }

    @Test
    void aRefundMarksTheLatestOrder() {
        StoreSubscription known = StoreSubscription.builder().id(9L).user(user).plan(proMax).storeReference(TOKEN)
                .state(StoreSubscriptionState.ACTIVE).expiresAt(LocalDateTime.now().plusDays(20)).build();
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, TOKEN))
                .thenReturn(Optional.of(known));
        StoreOrder order = StoreOrder.builder().id(4L).orderId("GPA.1234").build();
        when(storeOrderRepository.findTopByStoreSubscriptionIdOrderByPurchasedAtDescIdDesc(9L))
                .thenReturn(Optional.of(order));

        assertThat(sync.revokeGoogle(TOKEN)).isTrue();

        assertThat(order.getRefundedAt()).isNotNull();
    }

    @Test
    void aPlanChangeIsAnUpgradeOrADowngradeByPrice() {
        SubscriptionPlan premium = SubscriptionPlan.builder().name(PlanName.PREMIUM).price(BigDecimal.ONE).build();

        assertThat(StoreSubscriptionSync.orderKind(proMax, null, premium)).isEqualTo(StoreOrderKind.UPGRADE);
        assertThat(StoreSubscriptionSync.orderKind(premium, null, proMax)).isEqualTo(StoreOrderKind.DOWNGRADE);
        assertThat(StoreSubscriptionSync.orderKind(proMax, null, proMax)).isEqualTo(StoreOrderKind.RENEWAL);
        assertThat(StoreSubscriptionSync.orderKind(proMax, "GPA.1", premium)).isEqualTo(StoreOrderKind.RENEWAL);
    }

    @Test
    void deletedAccountNeverRegainsAccess() {
        user.setDeletedAt(LocalDateTime.now().minusDays(1));

        sync.applyGoogle(1L, TOKEN,
                purchase("SUBSCRIPTION_STATE_ACTIVE", Instant.now().plus(30, ChronoUnit.DAYS), true, null), false);

        assertThat(savedStoreSubscription().getUserSubscription().getStatus())
                .isEqualTo(SubscriptionStatus.CANCELLED);
    }

    @Test
    void googlePromoCodeInitialOrderRecordsZeroAmount() {
        Instant expiry = Instant.now().plus(30, ChronoUnit.DAYS);
        GooglePlaySubscription promoPurchase = new GooglePlaySubscription(
                "SUBSCRIPTION_STATE_ACTIVE",
                "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                null,
                "GPA.PROMO-1",
                false,
                null,
                Instant.now(),
                List.of(new GooglePlaySubscription.LineItem("pro_max", expiry, true, true)),
                new ObjectMapper().createObjectNode());

        sync.applyGoogle(1L, TOKEN, promoPurchase, false);

        StoreOrder order = savedOrder();
        assertThat(order.getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(order.getOfferType()).isEqualTo(StoreOrderOfferType.PROMO_CODE);
    }

    @Test
    void googleFreeTrialInitialOrderRecordsZeroAmountAndFreeTrialOfferType() {
        Instant expiry = Instant.now().plus(7, ChronoUnit.DAYS);
        GooglePlaySubscription trialPurchase = new GooglePlaySubscription(
                "SUBSCRIPTION_STATE_ACTIVE",
                "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                null,
                "GPA.TRIAL-1",
                false,
                null,
                Instant.now(),
                List.of(new GooglePlaySubscription.LineItem("pro_max", expiry, true, false, true)),
                new ObjectMapper().createObjectNode());

        sync.applyGoogle(1L, TOKEN, trialPurchase, false);

        StoreOrder order = savedOrder();
        assertThat(order.getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(order.getOfferType()).isEqualTo(StoreOrderOfferType.FREE_TRIAL);
    }

    @Test
    void googleRenewalAfterPromoCodeRecordsRegularPlanPrice() {
        Instant expiry = Instant.now().plus(30, ChronoUnit.DAYS);
        GooglePlaySubscription renewal = new GooglePlaySubscription(
                "SUBSCRIPTION_STATE_ACTIVE",
                "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                null,
                "GPA.PROMO-1..0",
                false,
                null,
                Instant.now(),
                List.of(new GooglePlaySubscription.LineItem("pro_max", expiry, true, true, true)),
                new ObjectMapper().createObjectNode());

        sync.applyGoogle(1L, TOKEN, renewal, false);

        StoreOrder order = savedOrder();
        assertThat(order.getAmount()).isEqualByComparingTo(proMax.getPrice());
        assertThat(order.getOfferType()).isEqualTo(StoreOrderOfferType.REGULAR);
    }

    private StoreSubscription savedStoreSubscription() {
        ArgumentCaptor<StoreSubscription> captor = ArgumentCaptor.forClass(StoreSubscription.class);
        verify(storeSubscriptionRepository).save(captor.capture());
        return captor.getValue();
    }

    private StoreOrder savedOrder() {
        ArgumentCaptor<StoreOrder> captor = ArgumentCaptor.forClass(StoreOrder.class);
        verify(storeOrderRepository).save(captor.capture());
        return captor.getValue();
    }

    private static GooglePlaySubscription purchase(String state, Instant expiry, boolean acknowledged,
                                                   String linkedToken) {
        return purchase(state, expiry, acknowledged, linkedToken, "GPA.1234");
    }

    private static GooglePlaySubscription purchase(String state, Instant expiry, boolean acknowledged,
                                                   String linkedToken, String orderId) {
        return new GooglePlaySubscription(
                state,
                acknowledged ? "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED" : "ACKNOWLEDGEMENT_STATE_PENDING",
                linkedToken,
                orderId,
                false,
                null,
                Instant.now(),
                List.of(new GooglePlaySubscription.LineItem("pro_max", expiry, true)),
                new ObjectMapper().createObjectNode());
    }
}
