package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.subscription.googleplay.GooglePlayBillingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily safety net for store subscriptions: re-asks Google Play about subscriptions near expiry or not yet
 * acknowledged, in case an RTDN was lost while the backend was down.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StoreSubscriptionReconcileJob {

    private final GooglePlayBillingService googlePlayBillingService;

    @Scheduled(cron = "${google-play.reconcile.cron:0 30 3 * * *}", zone = AppTimeZone.ID)
    public void reconcile() {
        int synced = googlePlayBillingService.reconcile();
        if (synced > 0) log.info("Reconciled {} Google Play subscriptions", synced);
    }
}
