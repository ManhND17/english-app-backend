package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.config.GooglePlayProperties;
import com.example.english_app.dto.request.billing.GooglePlayVerifyRequest;
import com.example.english_app.dto.request.billing.PubSubPushRequest;
import com.example.english_app.dto.response.billing.StoreSubscriptionResponse;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GooglePlayBillingServiceTest {

    private static final String PACKAGE = "com.nexlingo.app";
    private static final String TOKEN = "token-1";

    @Mock
    private GooglePlayClient client;
    @Mock
    private GooglePlayPushVerifier pushVerifier;
    @Mock
    private StoreSubscriptionSync sync;
    @Mock
    private StoreSubscriptionRepository storeSubscriptionRepository;
    @Mock
    private SubscriptionPlanRepository planRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private GooglePlayProperties properties;
    private GooglePlayBillingService service;

    @BeforeEach
    void setUp() {
        properties = new GooglePlayProperties();
        properties.setEnabled(true);
        properties.setPackageName(PACKAGE);
        properties.setAccountIdSalt("salt");
        service = new GooglePlayBillingService(properties, client, pushVerifier, sync, storeSubscriptionRepository,
                planRepository, objectMapper);
    }

    @Test
    void theProductListShowsTheDescriptionWithTheLimitsFilledIn() {
        SubscriptionPlan premium = SubscriptionPlan.builder().id(2L).name(PlanName.PREMIUM).googleProductId("premium")
                .durationDays(30).tutorDailyLimit(50).customScenarioLimit(20).customSessionTurnLimit(20)
                .description("Hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.").build();
        when(planRepository.findAllByGoogleProductIdIsNotNullOrderByPriceAsc()).thenReturn(List.of(premium));

        var products = service.products(1L).getProducts();

        assertThat(products).extracting(product -> product.getDescription())
                .containsExactly("Hỏi gia sư AI 50 câu mỗi ngày.");
    }

    @Test
    void verifyGrantsPlanAndAcknowledges() {
        when(client.getSubscription(TOKEN)).thenReturn(purchase(service.obfuscatedAccountId(1L), false));
        when(sync.applyGoogle(eq(1L), eq(TOKEN), any(), eq(false)))
                .thenReturn(snapshot(StoreSubscriptionState.ACTIVE, false));

        StoreSubscriptionResponse response = service.verify(1L, request("pro_max"));

        assertThat(response.getPlan()).isEqualTo(PlanName.PRO_MAX);
        assertThat(response.isEntitled()).isTrue();
        verify(client).acknowledge("pro_max", TOKEN);
        verify(sync).markAcknowledged(10L);
    }

    @Test
    void verifyStillSucceedsWhenAcknowledgeFails() {
        when(client.getSubscription(TOKEN)).thenReturn(purchase(service.obfuscatedAccountId(1L), false));
        when(sync.applyGoogle(eq(1L), eq(TOKEN), any(), eq(false)))
                .thenReturn(snapshot(StoreSubscriptionState.ACTIVE, false));
        doThrow(new AppException(ErrorCode.IAP_STORE_UNAVAILABLE)).when(client).acknowledge(any(), any());

        assertThat(service.verify(1L, request("pro_max")).isEntitled()).isTrue();
        verify(sync, never()).markAcknowledged(any());
    }

    @Test
    void verifyRejectsAnotherProduct() {
        when(client.getSubscription(TOKEN)).thenReturn(purchase(null, false));

        assertErrorCode(() -> service.verify(1L, request("premium")), ErrorCode.IAP_INVALID_PURCHASE);
        verify(sync, never()).applyGoogle(any(), any(), any(), anyBoolean());
    }

    @Test
    void verifyRejectsAProductionPurchaseWithoutAccountId() {
        when(client.getSubscription(TOKEN)).thenReturn(purchase(null, false));

        assertErrorCode(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);
        verify(sync, never()).applyGoogle(any(), any(), any(), anyBoolean());
    }

    @Test
    void verifyRejectsPurchaseMadeForAnotherAccount() {
        when(client.getSubscription(TOKEN)).thenReturn(purchase(service.obfuscatedAccountId(2L), false));

        assertErrorCode(() -> service.verify(1L, request("pro_max")),
                ErrorCode.IAP_PURCHASE_OWNED_BY_ANOTHER_ACCOUNT);
    }

    @Test
    void verifyRejectsTestPurchaseWhenNotAllowed() {
        properties.setAllowTestPurchases(false);
        when(client.getSubscription(TOKEN)).thenReturn(purchase(null, true));

        assertErrorCode(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_INVALID_PURCHASE);
    }

    @Test
    void disabledBillingIsUnavailable() {
        properties.setEnabled(false);

        assertErrorCode(() -> service.verify(1L, request("pro_max")), ErrorCode.IAP_STORE_UNAVAILABLE);
    }

    @Test
    void revokedNotificationRevokesKnownToken() {
        when(sync.isNotificationProcessed(BillingStore.GOOGLE, "m-1")).thenReturn(false);
        when(client.getSubscription(TOKEN)).thenReturn(purchase(null, false));
        when(sync.findGoogleOwner(TOKEN, null)).thenReturn(Optional.of(1L));
        when(sync.applyGoogle(eq(1L), eq(TOKEN), any(), eq(true)))
                .thenReturn(snapshot(StoreSubscriptionState.REVOKED, true));

        service.handlePush("Bearer x", push("m-1", PACKAGE, 12));

        verify(pushVerifier).verify("Bearer x");
        verify(client, never()).acknowledge(any(), any());
        verify(sync).recordNotification(BillingStore.GOOGLE, "m-1");
    }

    @Test
    void notificationForUnverifiedTokenWaitsForTheApp() {
        when(sync.isNotificationProcessed(BillingStore.GOOGLE, "m-2")).thenReturn(false);
        when(client.getSubscription(TOKEN)).thenReturn(purchase(null, false));
        when(sync.findGoogleOwner(TOKEN, null)).thenReturn(Optional.empty());

        service.handlePush("Bearer x", push("m-2", PACKAGE, 4));

        verify(sync, never()).applyGoogle(any(), any(), any(), anyBoolean());
        verify(sync).recordNotification(BillingStore.GOOGLE, "m-2");
    }

    @Test
    void duplicateNotificationIsSkipped() {
        when(sync.isNotificationProcessed(BillingStore.GOOGLE, "m-3")).thenReturn(true);

        service.handlePush("Bearer x", push("m-3", PACKAGE, 2));

        verify(client, never()).getSubscription(any());
    }

    @Test
    void notificationForAnotherPackageIsIgnored() {
        when(sync.isNotificationProcessed(BillingStore.GOOGLE, "m-4")).thenReturn(false);

        service.handlePush("Bearer x", push("m-4", "com.other.app", 2));

        verify(client, never()).getSubscription(any());
        verify(sync).recordNotification(BillingStore.GOOGLE, "m-4");
    }

    @Test
    void storeOutageDuringNotificationIsRetriedByPubSub() {
        when(sync.isNotificationProcessed(BillingStore.GOOGLE, "m-5")).thenReturn(false);
        when(client.getSubscription(TOKEN)).thenThrow(new AppException(ErrorCode.IAP_STORE_UNAVAILABLE));

        assertErrorCode(() -> service.handlePush("Bearer x", push("m-5", PACKAGE, 2)),
                ErrorCode.IAP_STORE_UNAVAILABLE);
        verify(sync, never()).recordNotification(any(), any());
    }

    @Test
    void unauthenticatedPushIsRejectedBeforeAnyWork() {
        doThrow(new AppException(ErrorCode.UNAUTHORIZED)).when(pushVerifier).verify(null);

        assertErrorCode(() -> service.handlePush(null, push("m-6", PACKAGE, 2)), ErrorCode.UNAUTHORIZED);
        verify(sync, never()).isNotificationProcessed(any(), any());
    }

    @Test
    void accountIdIsStableHexAndHidesTheUserId() {
        String id = service.obfuscatedAccountId(1L);

        assertThat(id).hasSize(64).isEqualTo(service.obfuscatedAccountId(1L)).doesNotContain(":");
        assertThat(id).isNotEqualTo(service.obfuscatedAccountId(2L));
    }

    private PubSubPushRequest push(String messageId, String packageName, int notificationType) {
        String json = """
                {"version":"1.0","packageName":"%s","eventTimeMillis":"1760000000000",
                 "subscriptionNotification":{"version":"1.0","notificationType":%d,"purchaseToken":"%s"}}
                """.formatted(packageName, notificationType, TOKEN);
        String data = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return new PubSubPushRequest(new PubSubPushRequest.Message(data, messageId, null), "sub");
    }

    private static GooglePlayVerifyRequest request(String productId) {
        return GooglePlayVerifyRequest.builder().productId(productId).purchaseToken(TOKEN).build();
    }

    private GooglePlaySubscription purchase(String accountId, boolean testPurchase) {
        return new GooglePlaySubscription("SUBSCRIPTION_STATE_ACTIVE", "ACKNOWLEDGEMENT_STATE_PENDING", null,
                "GPA.1", testPurchase, accountId, Instant.now(),
                List.of(new GooglePlaySubscription.LineItem("pro_max", Instant.now().plus(30, ChronoUnit.DAYS), true)),
                objectMapper.createObjectNode());
    }

    private static StoreSubscriptionSnapshot snapshot(StoreSubscriptionState state, boolean acknowledged) {
        return new StoreSubscriptionSnapshot(10L, BillingStore.GOOGLE, PlanName.PRO_MAX, "pro_max", TOKEN, state,
                LocalDateTime.now().plusDays(30), true, StoreEnvironment.PRODUCTION, acknowledged);
    }

    private static void assertErrorCode(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(expected);
    }
}
