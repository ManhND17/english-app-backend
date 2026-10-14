package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Google Play Billing: Play Developer API access and Real-time developer notifications (RTDN). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "google-play")
public class GooglePlayProperties {

    /** When false, the billing endpoints answer IAP_STORE_UNAVAILABLE and the reconcile job is skipped. */
    private boolean enabled = false;

    /** Android applicationId of the app, e.g. com.nexlingo.app. */
    private String packageName;

    /** Service account JSON key with access to the Play Console; takes precedence over credentialsPath. */
    private String credentialsJson;

    /** File path of the service account JSON key. */
    private String credentialsPath;

    /** Salt mixed into obfuscatedAccountId so the raw user id is never sent to Google. */
    private String accountIdSalt = "";

    /** Accept license-tester purchases (testPurchase). Keep true while testing on internal tracks. */
    private boolean allowTestPurchases = true;

    private String apiBaseUrl = "https://androidpublisher.googleapis.com";

    private PubSub pubsub = new PubSub();

    private Reconcile reconcile = new Reconcile();

    @Getter
    @Setter
    public static class PubSub {
        /** Verify the OIDC token Pub/Sub attaches to push requests. Only disable for local testing. */
        private boolean verifyToken = true;

        /** Audience configured on the push subscription (defaults to the endpoint URL in Pub/Sub). */
        private String audience;

        /** Service account the push subscription signs its tokens with. */
        private String serviceAccountEmail;
    }

    @Getter
    @Setter
    public static class Reconcile {
        /** Re-check subscriptions expiring within this many hours, in case a notification was lost. */
        private int expiringWithinHours = 48;
    }
}
