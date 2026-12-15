package com.example.english_app.service.subscription.appstore;

import com.example.english_app.config.AppStoreProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.billing.AppStoreNotificationRequest;
import com.example.english_app.dto.request.billing.AppStoreVerifyRequest;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.service.subscription.googleplay.StoreSubscriptionSnapshot;
import com.example.english_app.service.subscription.googleplay.StoreSubscriptionSync;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppStoreBillingServiceTest {

    private static final String BUNDLE = "com.nexlingo.app";
    private static final Instant NOW = Instant.parse("2026-12-05T03:00:00Z");
    private static final String SIGNED_TRANSACTION = "signed-transaction";
    private static final String SIGNED_PAYLOAD = "signed-payload";
    private static final String SIGNED_RENEWAL = "signed-renewal";

    @Mock
    private AppStoreJwsVerifier verifier;
    @Mock
    private StoreSubscriptionSync sync;
    @Mock
    private SubscriptionPlanRepository planRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private AppStoreProperties properties;
    private AppStoreBillingService service;

    @BeforeEach
    void setUp() {
        properties = new AppStoreProperties();
        properties.setEnabled(true);
        properties.setBundleId(BUNDLE);
        properties.setAccountTokenSalt("salt");
        properties.setAppAppleId(42L);
        service = new AppStoreBillingService(properties, verifier, sync, planRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void productsListAppStoreIdsWithTheUsersAccountToken() {
        SubscriptionPlan proMax = SubscriptionPlan.builder().id(3L).name(PlanName.PRO_MAX).appleProductId("pro_max")
                .durationDays(30).description("Gói cao nhất").build();
        when(planRepository.findAllByAppleProductIdIsNotNullOrderByPriceAsc()).thenReturn(List.of(proMax));

        var response = service.products(1L);

        assertThat(response.getBundleId()).isEqualTo(BUNDLE);
        assertThat(response.getAppAccountToken()).isEqualTo(service.appAccountToken(1L));
        assertThat(response.getProducts()).singleElement()
                .satisfies(product -> assertThat(product.getProductId()).isEqualTo("pro_max"));
    }

    @Test
    void accountTokenIsAStableUuidPerUser() {
        String token = service.appAccountToken(1L);

        assertThat(UUID.fromString(token).toString()).isEqualTo(token);
        assertThat(service.appAccountToken(1L)).isEqualTo(token);
        assertThat(service.appAccountToken(2L)).isNotEqualTo(token);
    }

    @Test
    void verifyGrantsAnActiveProductionPurchaseOfTheUser() {
        givenTransaction(transaction("Production", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30))));
        when(sync.applyApple(eq(1L), any())).thenReturn(snapshot());

        service.verify(1L, request("pro_max"));

        AppStoreSubscriptionUpdate update = appliedUpdate(1L);
        assertThat(update.state()).isEqualTo(StoreSubscriptionState.ACTIVE);
        assertThat(update.environment()).isEqualTo(StoreEnvironment.PRODUCTION);
        assertThat(update.autoRenewing()).isNull();
        assertThat(update.authoritative()).isFalse();
    }

    @Test
    void verifyMarksAnExpiredTransactionExpired() {
        givenTransaction(transaction("Production", service.appAccountToken(1L), NOW.minus(Duration.ofDays(1))));
        when(sync.applyApple(eq(1L), any())).thenReturn(snapshot());

        service.verify(1L, request("pro_max"));

        assertThat(appliedUpdate(1L).state()).isEqualTo(StoreSubscriptionState.EXPIRED);
    }

    @Test
    void verifyMarksARefundedTransactionRevoked() {
        ObjectNode transaction = transaction("Production", service.appAccountToken(1L), NOW.plus(Duration.ofDays(9)));
        transaction.put("revocationDate", NOW.toEpochMilli());
        givenTransaction(transaction);
        when(sync.applyApple(eq(1L), any())).thenReturn(snapshot());

        service.verify(1L, request("pro_max"));

        assertThat(appliedUpdate(1L).state()).isEqualTo(StoreSubscriptionState.REVOKED);
    }

    @Test
    void verifyRejectsAPurchaseMadeForAnotherUser() {
        givenTransaction(transaction("Production", service.appAccountToken(2L), NOW.plus(Duration.ofDays(30))));

        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
    }

    @Test
    void verifyRejectsAProductionPurchaseWithoutAccountToken() {
        givenTransaction(transaction("Production", null, NOW.plus(Duration.ofDays(30))));

        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);
    }

    @Test
    void sandboxWithoutAccountTokenCanOnlyRestoreAnExistingBinding() {
        properties.setAllowSandbox(true);
        givenTransaction(transaction("Sandbox", null, NOW.plus(Duration.ofDays(30))));
        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);
        when(sync.findAppleOwner(any())).thenReturn(java.util.Optional.of(1L));
        when(sync.applyApple(eq(1L), any())).thenReturn(snapshot());

        service.verify(1L, request("pro_max"));

        assertThat(appliedUpdate(1L).environment()).isEqualTo(StoreEnvironment.SANDBOX);
    }

    @Test
    void verifyRejectsSandboxWhenNotAllowedAndXcodeAlways() {
        givenTransaction(transaction("Sandbox", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30))));
        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);

        properties.setAllowSandbox(true);
        givenTransaction(transaction("Xcode", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30))));
        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);
    }

    @Test
    void verifyRejectsAnotherAppAnotherProductOrANonSubscription() {
        ObjectNode otherApp = transaction("Production", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30)));
        otherApp.put("bundleId", "com.other.app");
        givenTransaction(otherApp);
        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);

        givenTransaction(transaction("Production", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30))));
        assertError(() -> service.verify(1L, request("premium")), ErrorCode.IAP_INVALID_PURCHASE);

        ObjectNode consumable = transaction("Production", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30)));
        consumable.put("type", "Consumable");
        givenTransaction(consumable);
        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);
        verify(sync, never()).applyApple(anyLong(), any());
    }

    @Test
    void blankSaltCannotIssuePredictableAccountTokens() {
        properties.setAccountTokenSalt(" ");
        assertError(() -> service.products(1L), ErrorCode.IAP_STORE_UNAVAILABLE);
    }

    @Test
    void storeDisabledAnswersUnavailable() {
        properties.setEnabled(false);

        assertError(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_STORE_UNAVAILABLE);
    }

    @Test
    void renewalNotificationMirrorsStatusAndAutoRenew() {
        givenNotification("DID_RENEW", null, 1, true);
        when(verifier.verify(SIGNED_RENEWAL)).thenReturn(renewal(0, null));
        when(sync.findAppleOwner("1000")).thenReturn(Optional.of(1L));

        service.handleNotification(new AppStoreNotificationRequest(SIGNED_PAYLOAD));

        AppStoreSubscriptionUpdate update = appliedUpdate(1L);
        assertThat(update.state()).isEqualTo(StoreSubscriptionState.ACTIVE);
        assertThat(update.autoRenewing()).isFalse();
        assertThat(update.authoritative()).isTrue();
        verify(sync).recordNotification(BillingStore.APPLE, "uuid-1");
    }

    @Test
    void gracePeriodKeepsAccessUntilTheGraceEnds() {
        Instant graceEnds = NOW.plus(Duration.ofDays(6));
        givenNotification("DID_FAIL_TO_RENEW", "GRACE_PERIOD", 4, true);
        when(verifier.verify(SIGNED_RENEWAL)).thenReturn(renewal(1, graceEnds));
        when(sync.findAppleOwner("1000")).thenReturn(Optional.of(1L));

        service.handleNotification(new AppStoreNotificationRequest(SIGNED_PAYLOAD));

        AppStoreSubscriptionUpdate update = appliedUpdate(1L);
        assertThat(update.state()).isEqualTo(StoreSubscriptionState.IN_GRACE_PERIOD);
        assertThat(update.expiresAt()).isEqualTo(LocalDateTime.ofInstant(graceEnds, AppTimeZone.ZONE));
    }

    @Test
    void refundNotificationRevokes() {
        givenNotification("REFUND", null, 1, false);
        when(sync.findAppleOwner("1000")).thenReturn(Optional.of(1L));

        service.handleNotification(new AppStoreNotificationRequest(SIGNED_PAYLOAD));

        assertThat(appliedUpdate(1L).state()).isEqualTo(StoreSubscriptionState.REVOKED);
    }

    @Test
    void notificationForAPurchaseNotYetVerifiedWaitsForTheApp() {
        givenNotification("SUBSCRIBED", "INITIAL_BUY", 1, false);
        when(sync.findAppleOwner("1000")).thenReturn(Optional.empty());

        service.handleNotification(new AppStoreNotificationRequest(SIGNED_PAYLOAD));

        verify(sync, never()).applyApple(anyLong(), any());
        verify(sync).recordNotification(BillingStore.APPLE, "uuid-1");
    }

    @Test
    void notificationOfAnotherAppIsAcknowledgedWithoutChanges() {
        ObjectNode payload = notification("DID_RENEW", null, 1, false);
        ((ObjectNode) payload.path("data")).put("appAppleId", 7);
        when(verifier.verify(SIGNED_PAYLOAD)).thenReturn(payload);

        service.handleNotification(new AppStoreNotificationRequest(SIGNED_PAYLOAD));

        verify(sync, never()).applyApple(anyLong(), any());
        verify(sync).recordNotification(BillingStore.APPLE, "uuid-1");
    }

    @Test
    void redeliveredNotificationIsSkipped() {
        when(verifier.verify(SIGNED_PAYLOAD)).thenReturn(notification("DID_RENEW", null, 1, false));
        when(sync.isNotificationProcessed(BillingStore.APPLE, "uuid-1")).thenReturn(true);

        service.handleNotification(new AppStoreNotificationRequest(SIGNED_PAYLOAD));

        verify(sync, never()).findAppleOwner(any());
        verify(sync, never()).recordNotification(any(), any());
    }

    @Test
    void emptyNotificationIsRejected() {
        assertError(() -> service.handleNotification(new AppStoreNotificationRequest(" ")),
                ErrorCode.IAP_INVALID_PURCHASE);
    }

    private void givenTransaction(ObjectNode transaction) {
        when(verifier.verify(SIGNED_TRANSACTION)).thenReturn(transaction);
    }

    private void givenNotification(String type, String subtype, int status, boolean withRenewal) {
        when(verifier.verify(SIGNED_PAYLOAD)).thenReturn(notification(type, subtype, status, withRenewal));
        when(verifier.verify(SIGNED_TRANSACTION)).thenReturn(
                transaction("Production", service.appAccountToken(1L), NOW.plus(Duration.ofDays(30))));
    }

    private ObjectNode notification(String type, String subtype, int status, boolean withRenewal) {
        ObjectNode payload = objectMapper.createObjectNode()
                .put("notificationType", type)
                .put("notificationUUID", "uuid-1");
        if (subtype != null) {
            payload.put("subtype", subtype);
        }
        ObjectNode data = payload.putObject("data")
                .put("bundleId", BUNDLE)
                .put("appAppleId", 42)
                .put("environment", "Production")
                .put("status", status)
                .put("signedTransactionInfo", SIGNED_TRANSACTION);
        if (withRenewal) {
            data.put("signedRenewalInfo", SIGNED_RENEWAL);
        }
        return payload;
    }

    private ObjectNode transaction(String environment, String accountToken, Instant expires) {
        ObjectNode node = objectMapper.createObjectNode()
                .put("transactionId", "2000")
                .put("originalTransactionId", "1000")
                .put("bundleId", BUNDLE)
                .put("productId", "pro_max")
                .put("type", AppStoreTransaction.AUTO_RENEWABLE)
                .put("environment", environment)
                .put("purchaseDate", NOW.minus(Duration.ofDays(1)).toEpochMilli())
                .put("expiresDate", expires.toEpochMilli());
        if (accountToken != null) {
            node.put("appAccountToken", accountToken);
        }
        return node;
    }

    private ObjectNode renewal(int autoRenewStatus, Instant graceEnds) {
        ObjectNode node = objectMapper.createObjectNode().put("autoRenewStatus", autoRenewStatus);
        if (graceEnds != null) {
            node.put("gracePeriodExpiresDate", graceEnds.toEpochMilli());
        }
        return node;
    }

    private AppStoreSubscriptionUpdate appliedUpdate(Long userId) {
        ArgumentCaptor<AppStoreSubscriptionUpdate> captor = ArgumentCaptor.forClass(AppStoreSubscriptionUpdate.class);
        verify(sync).applyApple(eq(userId), captor.capture());
        return captor.getValue();
    }

    private static AppStoreVerifyRequest request(String productId) {
        return AppStoreVerifyRequest.builder().productId(productId).signedTransaction(SIGNED_TRANSACTION).build();
    }

    private static StoreSubscriptionSnapshot snapshot() {
        return new StoreSubscriptionSnapshot(9L, BillingStore.APPLE, PlanName.PRO_MAX, "pro_max", "1000",
                StoreSubscriptionState.ACTIVE, LocalDateTime.now().plusDays(30), true, StoreEnvironment.PRODUCTION,
                true);
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(code);
    }
}
