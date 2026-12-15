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
import com.example.english_app.service.course.EnrollmentLifecycleService;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.appstore.AppStoreSubscriptionUpdate;
import com.example.english_app.service.subscription.appstore.AppStoreTransaction;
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
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoreSubscriptionSyncAppleTest {

    private static final String ORIGINAL_ID = "1000";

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
    @Mock
    private NotificationOutboxService notificationOutboxService;
    @Mock
    private EnrollmentLifecycleService enrollmentLifecycleService;
    @InjectMocks
    private StoreSubscriptionSync sync;

    private User user;
    private SubscriptionPlan premium;
    private SubscriptionPlan proMax;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).build();
        premium = SubscriptionPlan.builder().id(2L).name(PlanName.PREMIUM).price(BigDecimal.ONE).durationDays(30)
                .appleProductId("premium").build();
        proMax = SubscriptionPlan.builder().id(3L).name(PlanName.PRO_MAX).price(BigDecimal.TEN).durationDays(30)
                .appleProductId("pro_max").build();
        when(planRepository.findByAppleProductId("premium")).thenReturn(Optional.of(premium));
        when(planRepository.findByAppleProductId("pro_max")).thenReturn(Optional.of(proMax));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(any(), any()))
                .thenReturn(Optional.empty());
        when(storeSubscriptionRepository.save(any(StoreSubscription.class))).thenAnswer(call -> call.getArgument(0));
        when(userSubscriptionRepository.save(any(UserSubscription.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void sandboxCannotOverwriteProductionOrActivateARealPlan() {
        AppStoreTransaction tx = new AppStoreTransaction("2001", ORIGINAL_ID, "com.nexlingo.app", "premium",
                AppStoreTransaction.AUTO_RENEWABLE, "token", AppStoreTransaction.SANDBOX, null, null, null, null);
        AppStoreSubscriptionUpdate sandbox = new AppStoreSubscriptionUpdate(tx, StoreSubscriptionState.ACTIVE,
                LocalDateTime.now().plusMinutes(10), true, StoreEnvironment.SANDBOX, false);
        StoreSubscriptionSnapshot result = sync.applyApple(1L, sandbox);
        assertThat(result.environment()).isEqualTo(StoreEnvironment.SANDBOX);
        assertThat(result.state()).isEqualTo(StoreSubscriptionState.ACTIVE);
        verify(userSubscriptionRepository, never()).save(any());
        verify(storeOrderRepository, never()).save(any());
        StoreSubscription prod = givenStored(proMax, "2000", LocalDateTime.now().plusDays(1));
        assertThatThrownBy(() -> sync.applyApple(1L, sandbox)).isInstanceOf(AppException.class);
        assertThat(prod.getEnvironment()).isEqualTo(StoreEnvironment.PRODUCTION);
        assertThat(prod.getLatestOrderId()).isEqualTo("2000");
    }

    @Test
    void firstPurchaseBindsTheOriginalTransactionAndGrantsThePlan() {
        StoreSubscriptionSnapshot snapshot = sync.applyApple(1L,
                update("pro_max", "2000", StoreSubscriptionState.ACTIVE, LocalDateTime.now().plusDays(30), false));

        assertThat(snapshot.store()).isEqualTo(BillingStore.APPLE);
        assertThat(snapshot.storeReference()).isEqualTo(ORIGINAL_ID);
        assertThat(snapshot.needsAcknowledgement()).isFalse();
        assertThat(saved().getUserSubscription().getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(order().getKind()).isEqualTo(StoreOrderKind.NEW);
        verify(enrollmentLifecycleService).notifyAdminsPlanActivated(eq(user), eq(PlanName.PRO_MAX), anyString());
    }

    @Test
    void turningOffAutoRenewKeepsAccessAsCanceled() {
        AppStoreSubscriptionUpdate update = new AppStoreSubscriptionUpdate(
                transaction("pro_max", "2000"), StoreSubscriptionState.ACTIVE, LocalDateTime.now().plusDays(10),
                false, StoreEnvironment.PRODUCTION, true);

        sync.applyApple(1L, update);

        assertThat(saved().getState()).isEqualTo(StoreSubscriptionState.CANCELED);
        assertThat(saved().getUserSubscription().getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void upgradeOnTheSameSubscriptionIsRecordedAsUpgrade() {
        givenStored(premium, "2000", LocalDateTime.now().plusDays(20));

        sync.applyApple(1L,
                update("pro_max", "2001", StoreSubscriptionState.ACTIVE, LocalDateTime.now().plusDays(30), true));

        assertThat(saved().getPlan()).isSameAs(proMax);
        assertThat(order().getKind()).isEqualTo(StoreOrderKind.UPGRADE);
    }

    @Test
    void renewalOfTheSamePlanIsRecordedAsRenewal() {
        givenStored(proMax, "2000", LocalDateTime.now().plusDays(1));

        sync.applyApple(1L,
                update("pro_max", "2001", StoreSubscriptionState.ACTIVE, LocalDateTime.now().plusDays(31), true));

        assertThat(order().getKind()).isEqualTo(StoreOrderKind.RENEWAL);
    }

    @Test
    void restoringAnOlderTransactionDoesNotUndoARenewal() {
        StoreSubscription stored = givenStored(proMax, "2001", LocalDateTime.now().plusDays(30));

        sync.applyApple(1L,
                update("pro_max", "2000", StoreSubscriptionState.EXPIRED, LocalDateTime.now().minusDays(1), false));

        assertThat(stored.getLatestOrderId()).isEqualTo("2001");
        verify(storeSubscriptionRepository, never()).save(any());
    }

    @Test
    void replayCannotReactivateARefundedTransaction() {
        LocalDateTime expiry = LocalDateTime.now().plusDays(20);
        StoreSubscription stored = givenStored(proMax, "2000", expiry);
        stored.setState(StoreSubscriptionState.REVOKED);

        StoreSubscriptionSnapshot result = sync.applyApple(1L,
                update("pro_max", "2000", StoreSubscriptionState.ACTIVE, expiry, false));

        assertThat(result.toResponse().isEntitled()).isFalse();
        verify(storeSubscriptionRepository, never()).save(any());
    }

    @Test
    void refundEndsAccessAndMarksTheOrderRefunded() {
        givenStored(proMax, "2000", LocalDateTime.now().plusDays(20));
        StoreOrder order = StoreOrder.builder().orderId("2000").build();
        when(storeOrderRepository.findTopByStoreSubscriptionIdOrderByPurchasedAtDescIdDesc(5L))
                .thenReturn(Optional.of(order));

        sync.applyApple(1L,
                update("pro_max", "2000", StoreSubscriptionState.REVOKED, LocalDateTime.now().plusDays(20), true));

        assertThat(saved().getUserSubscription().getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(order.getRefundedAt()).isNotNull();
    }

    @Test
    void subscriptionOfAnotherUserIsRejected() {
        StoreSubscription stored = givenStored(proMax, "2000", LocalDateTime.now().plusDays(20));
        stored.setUser(User.builder().id(9L).build());

        assertThatThrownBy(() -> sync.applyApple(1L,
                update("pro_max", "2001", StoreSubscriptionState.ACTIVE, LocalDateTime.now().plusDays(30), false)))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
    }

    @Test
    void appleFreePromoCodeRecordsZeroAmount() {
        AppStoreTransaction tx = new AppStoreTransaction("3001", ORIGINAL_ID, "com.nexlingo.app", "pro_max",
                AppStoreTransaction.AUTO_RENEWABLE, null, AppStoreTransaction.PRODUCTION, null, null, null,
                0L, "VND", "FREE_TRIAL", null);

        sync.applyApple(1L, new AppStoreSubscriptionUpdate(tx, StoreSubscriptionState.ACTIVE,
                LocalDateTime.now().plusDays(30), true, StoreEnvironment.PRODUCTION, false));

        StoreOrder saved = order();
        assertThat(saved.getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(saved.getOfferType()).isEqualTo(StoreOrderOfferType.FREE_TRIAL);
    }

    @Test
    void appleDiscountedVndOfferRecordsActualPaidAmount() {
        AppStoreTransaction tx = new AppStoreTransaction("3002", ORIGINAL_ID, "com.nexlingo.app", "pro_max",
                AppStoreTransaction.AUTO_RENEWABLE, null, AppStoreTransaction.PRODUCTION, null, null, null,
                199_000_000L, "VND", "PAY_UP_FRONT", null);

        sync.applyApple(1L, new AppStoreSubscriptionUpdate(tx, StoreSubscriptionState.ACTIVE,
                LocalDateTime.now().plusDays(30), true, StoreEnvironment.PRODUCTION, false));

        StoreOrder saved = order();
        assertThat(saved.getAmount()).isEqualByComparingTo(BigDecimal.valueOf(199_000));
        assertThat(saved.getOfferType()).isEqualTo(StoreOrderOfferType.DISCOUNT_OFFER);
    }

    private StoreSubscription givenStored(SubscriptionPlan plan, String latestTransactionId, LocalDateTime expiresAt) {
        UserSubscription entitlement = UserSubscription.builder().id(7L).user(user).plan(plan)
                .status(SubscriptionStatus.ACTIVE).startDate(LocalDateTime.now().minusDays(10)).endDate(expiresAt)
                .build();
        StoreSubscription stored = StoreSubscription.builder().id(5L).user(user).plan(plan).store(BillingStore.APPLE)
                .storeReference(ORIGINAL_ID).productId(plan.getAppleProductId()).latestOrderId(latestTransactionId)
                .state(StoreSubscriptionState.ACTIVE).expiresAt(expiresAt).environment(StoreEnvironment.PRODUCTION)
                .userSubscription(entitlement).build();
        when(storeSubscriptionRepository.findByStoreAndStoreReferenceForUpdate(BillingStore.APPLE, ORIGINAL_ID))
                .thenReturn(Optional.of(stored));
        return stored;
    }

    private static AppStoreSubscriptionUpdate update(String productId, String transactionId,
                                                     StoreSubscriptionState state, LocalDateTime expiresAt,
                                                     boolean authoritative) {
        return new AppStoreSubscriptionUpdate(transaction(productId, transactionId), state, expiresAt, null,
                StoreEnvironment.PRODUCTION, authoritative);
    }

    private static AppStoreTransaction transaction(String productId, String transactionId) {
        return new AppStoreTransaction(transactionId, ORIGINAL_ID, "com.nexlingo.app", productId,
                AppStoreTransaction.AUTO_RENEWABLE, null, AppStoreTransaction.PRODUCTION, null, null, null, null);
    }

    private StoreSubscription saved() {
        ArgumentCaptor<StoreSubscription> captor = ArgumentCaptor.forClass(StoreSubscription.class);
        verify(storeSubscriptionRepository).save(captor.capture());
        return captor.getValue();
    }

    private StoreOrder order() {
        ArgumentCaptor<StoreOrder> captor = ArgumentCaptor.forClass(StoreOrder.class);
        verify(storeOrderRepository).save(captor.capture());
        return captor.getValue();
    }
}
