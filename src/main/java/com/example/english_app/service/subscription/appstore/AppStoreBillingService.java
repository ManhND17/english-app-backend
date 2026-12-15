package com.example.english_app.service.subscription.appstore;

import com.example.english_app.config.AppStoreProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.billing.AppStoreNotificationRequest;
import com.example.english_app.dto.request.billing.AppStoreVerifyRequest;
import com.example.english_app.dto.response.billing.AppStoreProductsResponse;
import com.example.english_app.dto.response.billing.StoreSubscriptionResponse;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.service.subscription.PlanDescriptionTemplate;
import com.example.english_app.service.subscription.googleplay.StoreSubscriptionSync;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * App Store subscriptions: the app buys with StoreKit and sends the signed transaction here; the backend verifies
 * Apple's signature, checks the transaction belongs to this app and user, and grants the plan. Renewals, billing
 * problems and refunds arrive as App Store Server Notifications V2.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AppStoreBillingService {

    /** subtype of DID_FAIL_TO_RENEW while the user keeps access during Billing Grace Period. */
    private static final String SUBTYPE_GRACE_PERIOD = "GRACE_PERIOD";

    private final AppStoreProperties properties;
    private final AppStoreJwsVerifier verifier;
    private final StoreSubscriptionSync sync;
    private final SubscriptionPlanRepository planRepository;
    private final Clock clock;

    public AppStoreProductsResponse products(Long userId) {
        requireEnabled();
        return AppStoreProductsResponse.builder()
                .bundleId(properties.getBundleId())
                .appAccountToken(appAccountToken(userId))
                .products(planRepository.findAllByAppleProductIdIsNotNullOrderByPriceAsc().stream()
                        .map(plan -> AppStoreProductsResponse.Product.builder()
                                .planId(plan.getId())
                                .plan(plan.getName())
                                .productId(plan.getAppleProductId())
                                .durationDays(plan.getDurationDays())
                                .description(PlanDescriptionTemplate.render(plan))
                                .build())
                        .toList())
                .build();
    }

    /** Called by the app after every purchased/restored transaction; safe to repeat for the same transaction. */
    public StoreSubscriptionResponse verify(Long userId, AppStoreVerifyRequest request) {
        requireEnabled();
        AppStoreTransaction transaction = AppStoreTransaction.from(verifier.verify(request.getSignedTransaction()));
        StoreEnvironment environment = acceptedEnvironment(transaction);
        if (environment == null || !isOwnSubscription(transaction)
                || !request.getProductId().equals(transaction.productId())) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        // The app passes appAccountToken (from /products) when it buys. Without it anyone holding the signed
        // transaction could claim the purchase first; legacy sandbox receipts may only restore an existing binding.
        String token = transaction.appAccountToken();
        if (token == null && (environment != StoreEnvironment.SANDBOX
                || sync.findAppleOwner(transaction.originalTransactionId()).filter(userId::equals).isEmpty())) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        if (token != null && !token.equalsIgnoreCase(appAccountToken(userId))) {
            throw new AppException(ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
        }

        AppStoreSubscriptionUpdate update = new AppStoreSubscriptionUpdate(transaction,
                stateOf(transaction), toLocal(transaction.expiresDate()), null, environment, false);
        return sync.applyApple(userId, update).toResponse();
    }

    /**
     * Handles one App Store Server Notification V2. A forged payload is rejected; an unrelated or not yet verified
     * one is acknowledged so Apple stops retrying, while an unexpected failure answers non-2xx so Apple retries.
     */
    public void handleNotification(AppStoreNotificationRequest request) {
        requireEnabled();
        if (request == null || request.signedPayload() == null || request.signedPayload().isBlank()) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        JsonNode payload = verifier.verify(request.signedPayload());
        String notificationId = AppStoreJson.text(payload, "notificationUUID");
        if (notificationId == null) {
            throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
        }
        if (sync.isNotificationProcessed(BillingStore.APPLE, notificationId)) {
            return;
        }

        String type = AppStoreJson.text(payload, "notificationType");
        JsonNode data = payload.path("data");
        if (!isForThisApp(data)) {
            log.warn("App Store notification ({}) for another app or environment; ignored", type);
        } else if ("TEST".equals(type)) {
            log.info("App Store test notification received");
        } else if (data.hasNonNull("signedTransactionInfo")) {
            onSubscriptionNotification(type, AppStoreJson.text(payload, "subtype"), data);
        }
        sync.recordNotification(BillingStore.APPLE, notificationId);
    }

    String appAccountToken(Long userId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((properties.getAccountTokenSalt() + ":" + userId).getBytes(StandardCharsets.UTF_8));
            // RFC 9562 version 8 (custom) UUID from the first 128 bits of the hash.
            digest[6] = (byte) ((digest[6] & 0x0f) | 0x80);
            digest[8] = (byte) ((digest[8] & 0x3f) | 0x80);
            ByteBuffer bits = ByteBuffer.wrap(digest, 0, 16);
            return new UUID(bits.getLong(), bits.getLong()).toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void onSubscriptionNotification(String type, String subtype, JsonNode data) {
        AppStoreTransaction transaction = AppStoreTransaction.from(
                verifier.verify(AppStoreJson.text(data, "signedTransactionInfo")));
        StoreEnvironment environment = acceptedEnvironment(transaction);
        if (environment == null || !isOwnSubscription(transaction)
                || !transaction.environment().equals(AppStoreJson.text(data, "environment"))) {
            log.warn("App Store notification {} carries a transaction of another app or kind; ignored", type);
            return;
        }
        Optional<Long> owner = sync.findAppleOwner(transaction.originalTransactionId());
        if (owner.isEmpty()) {
            // Purchases are bound to a user only through verify, which carries the user's appAccountToken check.
            log.info("App Store notification {} for a subscription not yet verified by the app; waiting", type);
            return;
        }
        if (transaction.appAccountToken() != null
                && !transaction.appAccountToken().equalsIgnoreCase(appAccountToken(owner.get()))) {
            return;
        }
        String signedRenewal = AppStoreJson.text(data, "signedRenewalInfo");
        AppStoreRenewalInfo renewal = signedRenewal == null
                ? null
                : AppStoreRenewalInfo.from(verifier.verify(signedRenewal));

        StoreSubscriptionState state = stateOf(transaction, data.path("status").asInt(0), type, subtype);
        Instant expires = state == StoreSubscriptionState.IN_GRACE_PERIOD && renewal != null
                && renewal.gracePeriodExpiresDate() != null
                ? renewal.gracePeriodExpiresDate()
                : transaction.expiresDate();
        sync.applyApple(owner.get(), new AppStoreSubscriptionUpdate(transaction, state, toLocal(expires),
                renewal != null ? renewal.autoRenewing() : null, environment, true));
    }

    private StoreSubscriptionState stateOf(AppStoreTransaction transaction) {
        if (transaction.revocationDate() != null) {
            return StoreSubscriptionState.REVOKED;
        }
        Instant expires = transaction.expiresDate();
        return expires != null && expires.isAfter(clock.instant())
                ? StoreSubscriptionState.ACTIVE
                : StoreSubscriptionState.EXPIRED;
    }

    /** status is the subscription status Apple attaches to the notification (1 active … 5 revoked). */
    StoreSubscriptionState stateOf(AppStoreTransaction transaction, int status, String type, String subtype) {
        if (transaction.revocationDate() != null || "REFUND".equals(type) || "REVOKE".equals(type)) {
            return StoreSubscriptionState.REVOKED;
        }
        return switch (status) {
            case 1 -> StoreSubscriptionState.ACTIVE;
            case 2 -> StoreSubscriptionState.EXPIRED;
            case 3 -> StoreSubscriptionState.ON_HOLD;
            case 4 -> StoreSubscriptionState.IN_GRACE_PERIOD;
            case 5 -> StoreSubscriptionState.REVOKED;
            default -> SUBTYPE_GRACE_PERIOD.equals(subtype)
                    ? StoreSubscriptionState.IN_GRACE_PERIOD
                    : stateOf(transaction);
        };
    }

    /** PRODUCTION always; SANDBOX only when allowed; Xcode and local StoreKit testing never. Null = reject. */
    private StoreEnvironment acceptedEnvironment(AppStoreTransaction transaction) {
        if (AppStoreTransaction.PRODUCTION.equals(transaction.environment())) {
            return StoreEnvironment.PRODUCTION;
        }
        if (AppStoreTransaction.SANDBOX.equals(transaction.environment()) && properties.isAllowSandbox()) {
            return StoreEnvironment.SANDBOX;
        }
        return null;
    }

    private boolean isOwnSubscription(AppStoreTransaction transaction) {
        return properties.getBundleId().equals(transaction.bundleId())
                && AppStoreTransaction.AUTO_RENEWABLE.equals(transaction.type())
                && transaction.originalTransactionId() != null
                && transaction.transactionId() != null
                && transaction.productId() != null;
    }

    private boolean isForThisApp(JsonNode data) {
        if (!properties.getBundleId().equals(AppStoreJson.text(data, "bundleId"))) {
            return false;
        }
        String environment = AppStoreJson.text(data, "environment");
        if (AppStoreTransaction.SANDBOX.equals(environment)) {
            return properties.isAllowSandbox();
        }
        if (!AppStoreTransaction.PRODUCTION.equals(environment)) {
            return false;
        }
        Long appAppleId = properties.getAppAppleId();
        return appAppleId == null || appAppleId == data.path("appAppleId").asLong();
    }

    private void requireEnabled() {
        if (!properties.isEnabled() || properties.getAccountTokenSalt() == null
                || properties.getAccountTokenSalt().isBlank()) {
            throw new AppException(ErrorCode.IAP_STORE_UNAVAILABLE);
        }
    }

    private static LocalDateTime toLocal(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, AppTimeZone.ZONE);
    }
}
