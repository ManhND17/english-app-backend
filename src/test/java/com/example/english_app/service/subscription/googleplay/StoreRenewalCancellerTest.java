package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.subscription.StoreSubscription;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StoreRenewalCancellerTest {

    private final StoreSubscriptionRepository subscriptions = mock(StoreSubscriptionRepository.class);
    private final GooglePlayClient googlePlay = mock(GooglePlayClient.class);
    private final StoreRenewalCanceller canceller = new StoreRenewalCanceller(subscriptions, googlePlay);

    @Test
    void renewingGoogleSubscriptionsAreCancelledAndMarked() {
        StoreSubscription subscription = subscription();
        when(subscriptions.findByUserIdAndStoreAndAutoRenewingTrueAndStateIn(eq(42L), eq(BillingStore.GOOGLE),
                anyCollection())).thenReturn(List.of(subscription));

        canceller.cancelRenewals(42L);

        verify(googlePlay).cancel("pro_monthly", "purchase-token");
        assertThat(subscription.getAutoRenewing()).isFalse();
        verify(subscriptions).save(subscription);
    }

    @Test
    void googleUnreachableStopsBeforeMarkingAnything() {
        StoreSubscription subscription = subscription();
        when(subscriptions.findByUserIdAndStoreAndAutoRenewingTrueAndStateIn(eq(42L), eq(BillingStore.GOOGLE),
                anyCollection())).thenReturn(List.of(subscription));
        doThrow(new AppException(ErrorCode.IAP_STORE_UNAVAILABLE)).when(googlePlay).cancel(any(), any());

        assertThatThrownBy(() -> canceller.cancelRenewals(42L)).isInstanceOf(AppException.class);

        assertThat(subscription.getAutoRenewing()).isTrue();
        verify(subscriptions, never()).save(any());
    }

    private static StoreSubscription subscription() {
        StoreSubscription subscription = new StoreSubscription();
        subscription.setStore(BillingStore.GOOGLE);
        subscription.setProductId("pro_monthly");
        subscription.setStoreReference("purchase-token");
        subscription.setState(StoreSubscriptionState.ACTIVE);
        subscription.setAutoRenewing(true);
        return subscription;
    }
}
