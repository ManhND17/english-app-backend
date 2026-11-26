package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.config.GooglePlayProperties;
import com.example.english_app.dto.request.billing.GooglePlayVerifyRequest;
import com.example.english_app.dto.request.billing.PubSubPushRequest;
import com.example.english_app.dto.response.billing.GooglePlayProductsResponse;
import com.example.english_app.dto.response.billing.StoreSubscriptionResponse;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.service.subscription.PlanDescriptionTemplate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Google Play Billing for subscriptions: the app buys through Google Play, then sends the purchase token here;
 * the backend asks Google for the truth, grants the plan and acknowledges the purchase. Renewals, cancellations
 * and refunds arrive as Real-time developer notifications (RTDN) through Cloud Pub/Sub push.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GooglePlayBillingService {

    /** RTDN subscriptionNotification.notificationType for SUBSCRIPTION_REVOKED. */
    private static final int NOTIFICATION_REVOKED = 12;
    /** RTDN voidedPurchaseNotification.productType for subscriptions. */
    private static final int VOIDED_PRODUCT_SUBSCRIPTION = 1;
    private static final List<StoreSubscriptionState> RECONCILE_STATES = List.of(
            StoreSubscriptionState.PENDING, StoreSubscriptionState.ACTIVE, StoreSubscriptionState.IN_GRACE_PERIOD,
            StoreSubscriptionState.ON_HOLD, StoreSubscriptionState.PAUSED, StoreSubscriptionState.CANCELED);

    private final GooglePlayProperties properties;
    private final GooglePlayClient client;
    private final GooglePlayPushVerifier pushVerifier;
    private final StoreSubscriptionSync sync;
    private final StoreSubscriptionRepository storeSubscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final ObjectMapper objectMapper;

    public GooglePlayProductsResponse products(Long userId) {
        requireEnabled();
        List<GooglePlayProductsResponse.Product> products = planRepository
                .findAllByGoogleProductIdIsNotNullOrderByPriceAsc().stream()
                .map(plan -> GooglePlayProductsResponse.Product.builder()
                        .planId(plan.getId())
                        .plan(plan.getName())
                        .productId(plan.getGoogleProductId())
                        .durationDays(plan.getDurationDays())
                        .description(PlanDescriptionTemplate.render(plan))
                        .build())
                .toList();
        return GooglePlayProductsResponse.builder()
                .packageName(properties.getPackageName())
                .obfuscatedAccountId(obfuscatedAccountId(userId))
                .products(products)
                .build();
    }

    /** Called by the app after every purchased/restored purchase; safe to repeat for the same token. */
    public StoreSubscriptionResponse verify(Long userId, GooglePlayVerifyRequest request) {
        requireEnabled();
        GooglePlaySubscription purchase = client.getSubscription(request.getPurchaseToken());
        if (!purchase.hasProduct(request.getProductId())) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        if (purchase.testPurchase() && !properties.isAllowTestPurchases()) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        // The app passes obfuscatedAccountId (from /products) when it starts the purchase. Without it anyone holding
        // the token could claim the purchase first; only test purchases may lack it.
        String accountId = purchase.obfuscatedAccountId();
        if (accountId == null && !purchase.testPurchase()) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        if (accountId != null && !accountId.equals(obfuscatedAccountId(userId))) {
            throw new AppException(ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
        }

        StoreSubscriptionSnapshot snapshot = sync.applyGoogle(userId, request.getPurchaseToken(), purchase, false);
        acknowledgeIfNeeded(snapshot);
        return toResponse(snapshot);
    }

    /**
     * Handles one Pub/Sub push. Throwing makes the endpoint answer non-2xx so Pub/Sub redelivers; malformed or
     * unrelated messages are logged and acknowledged so they are not retried forever.
     */
    public void handlePush(String authorization, PubSubPushRequest request) {
        requireEnabled();
        pushVerifier.verify(authorization);
        if (request == null || request.message() == null || request.message().data() == null
                || request.message().messageId() == null) {
            log.warn("RTDN push without message data; ignored");
            return;
        }
        String messageId = request.message().messageId();
        if (sync.isNotificationProcessed(BillingStore.GOOGLE, messageId)) {
            return;
        }

        JsonNode notification;
        try {
            notification = objectMapper.readTree(Base64.getDecoder().decode(request.message().data()));
        } catch (IOException | IllegalArgumentException e) {
            log.warn("RTDN push {} has unreadable data; ignored", messageId);
            return;
        }

        String packageName = notification.path("packageName").asText(null);
        if (!properties.getPackageName().equals(packageName)) {
            log.warn("RTDN {} for another package ({}); ignored", messageId, packageName);
        } else if (notification.has("testNotification")) {
            log.info("RTDN test notification received: {}", messageId);
        } else if (notification.has("subscriptionNotification")) {
            JsonNode body = notification.get("subscriptionNotification");
            onSubscriptionNotification(body.path("notificationType").asInt(), body.path("purchaseToken").asText(null));
        } else if (notification.has("voidedPurchaseNotification")) {
            JsonNode body = notification.get("voidedPurchaseNotification");
            if (body.path("productType").asInt() == VOIDED_PRODUCT_SUBSCRIPTION) {
                onVoidedPurchase(body.path("purchaseToken").asText(null));
            }
        }
        sync.recordNotification(BillingStore.GOOGLE, messageId);
    }

    /** Re-checks subscriptions near expiry or not yet acknowledged, in case a notification was lost. */
    public int reconcile() {
        if (!properties.isEnabled()) {
            return 0;
        }
        LocalDateTime horizon = LocalDateTime.now().plusHours(properties.getReconcile().getExpiringWithinHours());
        int synced = 0;
        for (StoreSubscriptionRepository.ReconcileTarget target : storeSubscriptionRepository
                .findForReconcile(BillingStore.GOOGLE, RECONCILE_STATES, horizon)) {
            try {
                GooglePlaySubscription purchase = client.getSubscription(target.getStoreReference());
                acknowledgeIfNeeded(sync.applyGoogle(target.getUserId(), target.getStoreReference(), purchase, false));
                synced++;
            } catch (RuntimeException e) {
                log.warn("Google Play reconcile failed for userId={}: {}", target.getUserId(), e.getMessage());
            }
        }
        return synced;
    }

    String obfuscatedAccountId(Long userId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((properties.getAccountIdSalt() + ":" + userId).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void onSubscriptionNotification(int notificationType, String purchaseToken) {
        if (purchaseToken == null) {
            return;
        }
        GooglePlaySubscription purchase;
        try {
            purchase = client.getSubscription(purchaseToken);
        } catch (AppException e) {
            if (e.getErrorCode() == ErrorCode.IAP_INVALID_PURCHASE) {
                log.warn("RTDN type {} for a token Google no longer knows; ignored", notificationType);
                return;
            }
            throw e;
        }
        Optional<Long> owner = sync.findGoogleOwner(purchaseToken, purchase.linkedPurchaseToken());
        if (owner.isEmpty()) {
            // The app has not called verify yet; it will, and Google keeps the purchase until acknowledged.
            log.info("RTDN type {} for a token not yet verified by the app; waiting for verify", notificationType);
            return;
        }
        StoreSubscriptionSnapshot snapshot = sync.applyGoogle(owner.get(), purchaseToken, purchase,
                notificationType == NOTIFICATION_REVOKED);
        acknowledgeIfNeeded(snapshot);
    }

    private void onVoidedPurchase(String purchaseToken) {
        if (purchaseToken != null && !sync.revokeGoogle(purchaseToken)) {
            log.warn("Voided purchase for a token never verified here; ignored");
        }
    }

    /** Failure is tolerated: the next verify, notification or reconcile run retries within Google's 3 days. */
    private void acknowledgeIfNeeded(StoreSubscriptionSnapshot snapshot) {
        if (!snapshot.needsAcknowledgement()) {
            return;
        }
        try {
            client.acknowledge(snapshot.productId(), snapshot.storeReference());
            sync.markAcknowledged(snapshot.id());
        } catch (AppException e) {
            log.warn("Acknowledging Google Play purchase {} failed; will retry", snapshot.id());
        }
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new AppException(ErrorCode.IAP_STORE_UNAVAILABLE);
        }
    }

    private static StoreSubscriptionResponse toResponse(StoreSubscriptionSnapshot snapshot) {
        LocalDateTime expiresAt = snapshot.expiresAt();
        return StoreSubscriptionResponse.builder()
                .plan(snapshot.plan())
                .store(snapshot.store())
                .productId(snapshot.productId())
                .state(snapshot.state())
                .entitled(snapshot.state().grantsAccess() && expiresAt != null
                        && expiresAt.isAfter(LocalDateTime.now()))
                .expiresAt(expiresAt)
                .autoRenewing(snapshot.autoRenewing())
                .environment(snapshot.environment())
                .build();
    }
}
