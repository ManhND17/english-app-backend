package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreOrderKind;
import com.example.english_app.entity.enums.StoreOrderOfferType;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.StoreNotification;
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
import com.example.english_app.service.subscription.appstore.AppStoreSubscriptionUpdate;
import com.example.english_app.service.subscription.appstore.AppStoreTransaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.service.course.EnrollmentLifecycleService;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PaymentService;

/**
 * Writes what Google Play reports about a purchase token into store_subscriptions and its user_subscriptions row,
 * which stays the single source of entitlement for the rest of the app (AiPlanLimits).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StoreSubscriptionSync {

    private final StoreSubscriptionRepository storeSubscriptionRepository;
    private final StoreNotificationRepository storeNotificationRepository;
    private final StoreOrderRepository storeOrderRepository;
    private final UserSubscriptionRepository userSubscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final UserRepository userRepository;
    private final NotificationOutboxService notificationOutboxService;
    private final EnrollmentLifecycleService enrollmentLifecycleService;

    /** Owner of a known token, else owner of the token it replaces (an upgrade bought outside the verify call). */
    @Transactional(readOnly = true)
    public Optional<Long> findGoogleOwner(String purchaseToken, String linkedPurchaseToken) {
        Optional<Long> owner = storeSubscriptionRepository
                .findByStoreAndStoreReference(BillingStore.GOOGLE, purchaseToken)
                .map(subscription -> subscription.getUser().getId());
        if (owner.isPresent() || linkedPurchaseToken == null) {
            return owner;
        }
        return storeSubscriptionRepository
                .findByStoreAndStoreReference(BillingStore.GOOGLE, linkedPurchaseToken)
                .map(subscription -> subscription.getUser().getId());
    }

    /**
     * Binds the token to the user on first sight, then mirrors the purchase.
     *
     * @param revoked the store reported a refund or revocation; access ends now whatever the purchase says
     */
    @Transactional
    public StoreSubscriptionSnapshot applyGoogle(Long userId, String purchaseToken, GooglePlaySubscription purchase,
                                                 boolean revoked) {
        GooglePlaySubscription.LineItem item = purchase.lineItem();
        if (item == null) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        SubscriptionPlan plan = planRepository.findByGoogleProductId(item.productId())
                .orElseThrow(() -> new AppException(ErrorCode.PLAN_NOT_FOUND));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        StoreSubscription subscription = storeSubscriptionRepository
                .findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, purchaseToken)
                .orElse(null);
        if (subscription != null && !subscription.getUser().getId().equals(userId)) {
            throw new AppException(ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
        }
        if (subscription == null) {
            subscription = StoreSubscription.builder()
                    .user(user)
                    .store(BillingStore.GOOGLE)
                    .storeReference(purchaseToken)
                    .build();
        }

        boolean wasTokenActive = subscription.getUserSubscription() != null
                && subscription.getUserSubscription().getStatus() == SubscriptionStatus.ACTIVE;
        var previousTokenPlan = subscription.getPlan() != null ? subscription.getPlan().getName() : null;
        String previousOrderId = subscription.getLatestOrderId();

        SubscriptionPlan replacedPlan = replaceLinkedToken(userId, purchase.linkedPurchaseToken());

        StoreSubscriptionState state = revoked || subscription.getState() == StoreSubscriptionState.REVOKED
                ? StoreSubscriptionState.REVOKED
                : googleState(purchase.subscriptionState());
        subscription.setPlan(plan);
        subscription.setProductId(item.productId());
        subscription.setLatestOrderId(purchase.latestOrderId());
        subscription.setState(state);
        subscription.setAutoRenewing(item.autoRenewEnabled());
        subscription.setExpiresAt(toLocal(item.expiryTime()));
        subscription.setEnvironment(purchase.testPurchase() ? StoreEnvironment.SANDBOX : StoreEnvironment.PRODUCTION);
        subscription.setAcknowledged(purchase.acknowledged());
        subscription.setRawPayload(purchase.raw());
        syncEntitlement(subscription, toLocal(purchase.startTime()));

        StoreSubscription saved = storeSubscriptionRepository.save(subscription);
        if (state == StoreSubscriptionState.REVOKED) {
            markLatestOrderRefunded(saved);
        } else if (state != StoreSubscriptionState.PENDING) {
            StoreOrderOfferType offerType = googleOfferType(purchase, previousOrderId);
            BigDecimal amount = offerType == StoreOrderOfferType.REGULAR ? plan.getPrice() : BigDecimal.ZERO;
            recordOrder(saved, previousOrderId, replacedPlan, amount, offerType);
        }
        afterEntitlementChange(saved, wasTokenActive, previousTokenPlan, "google:");
        log.info("Google Play subscription synced: product={}, state={}",
                saved.getProductId(), saved.getState());
        return StoreSubscriptionSnapshot.of(saved);
    }

    @Transactional(readOnly = true)
    public Optional<Long> findAppleOwner(String originalTransactionId) {
        return storeSubscriptionRepository
                .findByStoreAndStoreReference(BillingStore.APPLE, originalTransactionId)
                .map(subscription -> subscription.getUser().getId());
    }

    /**
     * Binds the original transaction to the user on first sight, then mirrors what the App Store reports. Apple keeps
     * one originalTransactionId for the whole subscription, so upgrades and downgrades update the same row.
     */
    @Transactional
    public StoreSubscriptionSnapshot applyApple(Long userId, AppStoreSubscriptionUpdate update) {
        AppStoreTransaction transaction = update.transaction();
        SubscriptionPlan plan = planRepository.findByAppleProductId(transaction.productId())
                .orElseThrow(() -> new AppException(ErrorCode.PLAN_NOT_FOUND));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        StoreSubscription subscription = storeSubscriptionRepository
                .findByStoreAndStoreReferenceForUpdate(BillingStore.APPLE, transaction.originalTransactionId())
                .orElse(null);
        if (subscription != null && subscription.getEnvironment() != update.environment()) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        if (subscription != null && !subscription.getUser().getId().equals(userId)) {
            throw new AppException(ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
        }
        if (subscription == null) {
            subscription = StoreSubscription.builder()
                    .user(user)
                    .store(BillingStore.APPLE)
                    .storeReference(transaction.originalTransactionId())
                    .build();
        } else if (isOlderThanStored(subscription, update)) {
            return StoreSubscriptionSnapshot.of(subscription);
        }

        boolean wasTokenActive = subscription.getUserSubscription() != null
                && subscription.getUserSubscription().getStatus() == SubscriptionStatus.ACTIVE;
        SubscriptionPlan previousPlan = subscription.getPlan();
        String previousOrderId = subscription.getLatestOrderId();

        boolean autoRenewing = update.autoRenewing() != null
                ? update.autoRenewing()
                : !Boolean.FALSE.equals(subscription.getAutoRenewing());
        StoreSubscriptionState state = update.state() == StoreSubscriptionState.ACTIVE && !autoRenewing
                ? StoreSubscriptionState.CANCELED
                : update.state();
        subscription.setPlan(plan);
        subscription.setProductId(transaction.productId());
        subscription.setLatestOrderId(transaction.transactionId());
        subscription.setState(state);
        subscription.setAutoRenewing(autoRenewing);
        subscription.setExpiresAt(update.expiresAt());
        subscription.setEnvironment(update.environment());
        subscription.setAcknowledged(true);
        subscription.setRawPayload(transaction.raw());
        // Keep verified sandbox state on the store row without granting a production plan.
        if (update.environment() == StoreEnvironment.SANDBOX) {
            return StoreSubscriptionSnapshot.of(storeSubscriptionRepository.save(subscription));
        }
        syncEntitlement(subscription, toLocal(transaction.purchaseDate()));

        StoreSubscription saved = storeSubscriptionRepository.save(subscription);
        BigDecimal appleAmount = transaction.paidAmountInVnd(plan.getPrice());
        StoreOrderOfferType appleOfferType = transaction.offerType(plan.getPrice());
        if (state == StoreSubscriptionState.REVOKED) {
            markLatestOrderRefunded(saved);
        } else if (previousPlan != null && !previousPlan.getId().equals(plan.getId())) {
            recordOrder(saved, null, previousPlan, appleAmount, appleOfferType);
        } else {
            recordOrder(saved, previousOrderId, null, appleAmount, appleOfferType);
        }
        afterEntitlementChange(saved, wasTokenActive, previousPlan != null ? previousPlan.getName() : null, "apple:");
        log.info("App Store subscription synced: product={}, state={}",
                saved.getProductId(), saved.getState());
        return StoreSubscriptionSnapshot.of(saved);
    }

    /** Refund or chargeback of a known token. Returns false when the token was never verified here. */
    @Transactional
    public boolean revokeGoogle(String purchaseToken) {
        Optional<StoreSubscription> found = storeSubscriptionRepository
                .findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, purchaseToken);
        found.ifPresent(subscription -> {
            subscription.setState(StoreSubscriptionState.REVOKED);
            syncEntitlement(subscription, null);
            markLatestOrderRefunded(subscription);
            enrollmentLifecycleService.cancelIneligiblePendingForStudent(subscription.getUser().getId());
            log.info("Google Play subscription revoked: product={}", subscription.getProductId());
        });
        return found.isPresent();
    }

    @Transactional
    public void markAcknowledged(Long storeSubscriptionId) {
        storeSubscriptionRepository.findById(storeSubscriptionId)
                .ifPresent(subscription -> subscription.setAcknowledged(true));
    }

    @Transactional(readOnly = true)
    public boolean isNotificationProcessed(BillingStore store, String messageId) {
        return storeNotificationRepository.existsByStoreAndMessageId(store, messageId);
    }

    @Transactional
    public void recordNotification(BillingStore store, String messageId) {
        if (!storeNotificationRepository.existsByStoreAndMessageId(store, messageId)) {
            storeNotificationRepository.save(StoreNotification.builder().store(store).messageId(messageId).build());
        }
    }

    /** A restore can send an old transaction; it must not undo a renewal already stored. */
    private static boolean isOlderThanStored(StoreSubscription subscription, AppStoreSubscriptionUpdate update) {
        if (!update.authoritative() && subscription.getState() == StoreSubscriptionState.REVOKED
                && java.util.Objects.equals(subscription.getLatestOrderId(), update.transaction().transactionId())) {
            return true;
        }
        return !update.authoritative()
                && update.state() != StoreSubscriptionState.REVOKED
                && subscription.getExpiresAt() != null
                && update.expiresAt() != null
                && update.expiresAt().isBefore(subscription.getExpiresAt());
    }

    private void afterEntitlementChange(StoreSubscription saved, boolean wasTokenActive, PlanName previousTokenPlan,
                                        String eventKeyPrefix) {
        UserSubscription entitlement = saved.getUserSubscription();
        if (entitlement == null) {
            return;
        }
        if (entitlement.getStatus() == SubscriptionStatus.ACTIVE
                && (!wasTokenActive || previousTokenPlan != saved.getPlan().getName())) {
            enrollmentLifecycleService.notifyAdminsPlanActivated(
                    saved.getUser(),
                    saved.getPlan().getName(),
                    eventKeyPrefix + entitlement.getId() + ":" + entitlement.getStartDate());
        } else if (entitlement.getStatus() != SubscriptionStatus.ACTIVE) {
            enrollmentLifecycleService.cancelIneligiblePendingForStudent(saved.getUser().getId());
        }
    }

    /** Marks the token this purchase replaces as REPLACED and returns its plan, or null when there is none. */
    private SubscriptionPlan replaceLinkedToken(Long userId, String linkedPurchaseToken) {
        if (linkedPurchaseToken == null) {
            return null;
        }
        StoreSubscription old = storeSubscriptionRepository
                .findByStoreAndStoreReferenceForUpdate(BillingStore.GOOGLE, linkedPurchaseToken)
                .orElse(null);
        if (old == null) {
            return null;
        }
        if (!old.getUser().getId().equals(userId)) {
            log.warn("Linked purchase token belongs to another user; not replaced");
            return null;
        }
        if (old.getState() != StoreSubscriptionState.REPLACED) {
            old.setState(StoreSubscriptionState.REPLACED);
            syncEntitlement(old, null);
        }
        return old.getPlan();
    }

    /** One row per paid order id; the same purchase is synced many times (verify, notifications, reconcile). */
    private void recordOrder(StoreSubscription subscription, String previousOrderId, SubscriptionPlan replacedPlan,
                             BigDecimal amount, StoreOrderOfferType offerType) {
        String orderId = subscription.getLatestOrderId();
        if (orderId == null || storeOrderRepository.existsByOrderId(orderId)) {
            return;
        }
        storeOrderRepository.save(StoreOrder.builder()
                .storeSubscription(subscription)
                .user(subscription.getUser())
                .plan(subscription.getPlan())
                .orderId(orderId)
                .kind(orderKind(subscription.getPlan(), previousOrderId, replacedPlan))
                .offerType(offerType != null ? offerType : StoreOrderOfferType.REGULAR)
                .amount(amount != null ? amount : subscription.getPlan().getPrice())
                .environment(subscription.getEnvironment())
                .purchasedAt(LocalDateTime.now())
                .build());
    }

    /**
     * Google Play promo codes (signupPromotion) and free trials (offerPhase.freeTrial) grant the initial cycle at
     * 0 VND; subsequent renewals carry ".." in the order id (e.g. GPA.1234..0) and charge the regular plan price.
     */
    static StoreOrderOfferType googleOfferType(GooglePlaySubscription purchase, String previousOrderId) {
        String orderId = purchase.latestOrderId();
        boolean isRenewal = previousOrderId != null || (orderId != null && orderId.contains(".."));
        if (!isRenewal && purchase.hasSignupPromotion()) {
            return StoreOrderOfferType.PROMO_CODE;
        }
        if (!isRenewal && purchase.hasFreeTrial()) {
            return StoreOrderOfferType.FREE_TRIAL;
        }
        return StoreOrderOfferType.REGULAR;
    }

    static StoreOrderKind orderKind(SubscriptionPlan plan, String previousOrderId, SubscriptionPlan replacedPlan) {
        if (previousOrderId != null) {
            return StoreOrderKind.RENEWAL;
        }
        if (replacedPlan == null) {
            return StoreOrderKind.NEW;
        }
        int byPrice = plan.getPrice().compareTo(replacedPlan.getPrice());
        if (byPrice == 0) {
            return StoreOrderKind.RENEWAL;
        }
        return byPrice > 0 ? StoreOrderKind.UPGRADE : StoreOrderKind.DOWNGRADE;
    }

    private void markLatestOrderRefunded(StoreSubscription subscription) {
        if (subscription.getId() == null) {
            return;
        }
        storeOrderRepository.findTopByStoreSubscriptionIdOrderByPurchasedAtDescIdDesc(subscription.getId())
                .filter(order -> order.getRefundedAt() == null)
                .ifPresent(order -> order.setRefundedAt(LocalDateTime.now()));
    }

    /** Mirrors the store state onto the subscription's user_subscriptions row, creating it on first sync. */
    private void syncEntitlement(StoreSubscription subscription, LocalDateTime startedAt) {
        LocalDateTime now = LocalDateTime.now();
        UserSubscription entitlement = subscription.getUserSubscription();
        boolean wasActive = entitlement != null && entitlement.getStatus() == SubscriptionStatus.ACTIVE;
        if (entitlement == null) {
            entitlement = UserSubscription.builder()
                    .user(subscription.getUser())
                    .startDate(startedAt != null ? startedAt : now)
                    .endDate(now)
                    .build();
        }
        entitlement.setPlan(subscription.getPlan());

        StoreSubscriptionState state = subscription.getState();
        LocalDateTime expiresAt = subscription.getExpiresAt();
        boolean accountDeleted = subscription.getUser().getDeletedAt() != null;
        if (!accountDeleted && state.grantsAccess() && expiresAt != null && expiresAt.isAfter(now)) {
            entitlement.setStatus(SubscriptionStatus.ACTIVE);
            entitlement.setEndDate(expiresAt);
        } else if (!accountDeleted && state == StoreSubscriptionState.PENDING) {
            entitlement.setStatus(SubscriptionStatus.PENDING_PAYMENT);
            entitlement.setEndDate(expiresAt != null ? expiresAt : now);
        } else if (accountDeleted || state == StoreSubscriptionState.REVOKED
                || state == StoreSubscriptionState.REPLACED) {
            entitlement.setStatus(SubscriptionStatus.CANCELLED);
            entitlement.setEndDate(earlier(entitlement.getEndDate(), now));
        } else {
            entitlement.setStatus(SubscriptionStatus.EXPIRED);
            entitlement.setEndDate(expiresAt != null ? earlier(expiresAt, now) : now);
        }
        UserSubscription saved = userSubscriptionRepository.save(entitlement);
        subscription.setUserSubscription(saved);
        // A purchase or a return to ACTIVE, not each monthly renewal of an active plan.
        if (!wasActive && saved.getStatus() == SubscriptionStatus.ACTIVE) {
            notificationOutboxService.enqueue(subscription.getUser().getId(), NotificationType.SYSTEM,
                    "Gói của bạn đã được kích hoạt", PaymentService.planActivatedBody(saved),
                    "plan-activated:" + saved.getId() + ":" + saved.getStartDate(),
                    NotificationOutboxService.target("SUBSCRIPTION"));
        }
    }

    static StoreSubscriptionState googleState(String subscriptionState) {
        if (subscriptionState == null) {
            return StoreSubscriptionState.EXPIRED;
        }
        return switch (subscriptionState) {
            case "SUBSCRIPTION_STATE_PENDING" -> StoreSubscriptionState.PENDING;
            case "SUBSCRIPTION_STATE_ACTIVE" -> StoreSubscriptionState.ACTIVE;
            case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD" -> StoreSubscriptionState.IN_GRACE_PERIOD;
            case "SUBSCRIPTION_STATE_ON_HOLD" -> StoreSubscriptionState.ON_HOLD;
            case "SUBSCRIPTION_STATE_PAUSED" -> StoreSubscriptionState.PAUSED;
            case "SUBSCRIPTION_STATE_CANCELED" -> StoreSubscriptionState.CANCELED;
            default -> StoreSubscriptionState.EXPIRED;
        };
    }

    private static LocalDateTime toLocal(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, AppTimeZone.ZONE);
    }

    private static LocalDateTime earlier(LocalDateTime a, LocalDateTime b) {
        return a == null || b.isBefore(a) ? b : a;
    }
}
