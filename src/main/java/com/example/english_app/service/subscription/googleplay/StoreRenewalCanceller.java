package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.subscription.StoreSubscription;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.Set;

/**
 * Stops Google Play from renewing (and charging) an account's subscriptions before the account is deleted. Runs
 * outside any database transaction: it calls Google once per subscription.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StoreRenewalCanceller {

    /** States in which Google will still renew the subscription. */
    private static final Set<StoreSubscriptionState> RENEWING = EnumSet.of(
            StoreSubscriptionState.ACTIVE, StoreSubscriptionState.IN_GRACE_PERIOD,
            StoreSubscriptionState.ON_HOLD, StoreSubscriptionState.PAUSED);

    private final StoreSubscriptionRepository subscriptions;
    private final GooglePlayClient googlePlay;

    /**
     * Cancels auto-renewal of every renewing Google Play subscription of the account; the access already paid for
     * runs until expiry. Throws {@code IAP_STORE_UNAVAILABLE} when Google cannot be reached, so the account is not
     * deleted while it would keep being charged: the deletion job retries, an admin delete reports the error.
     * Subscriptions already cancelled here are not called again on a retry.
     */
    public void cancelRenewals(Long userId) {
        for (StoreSubscription subscription : subscriptions.findByUserIdAndStoreAndAutoRenewingTrueAndStateIn(
                userId, BillingStore.GOOGLE, RENEWING)) {
            googlePlay.cancel(subscription.getProductId(), subscription.getStoreReference());
            subscription.setAutoRenewing(false);
            subscriptions.save(subscription);
            log.info("Google Play renewal cancelled before account deletion: userId={}, storeSubscriptionId={}",
                    userId, subscription.getId());
        }
    }
}
