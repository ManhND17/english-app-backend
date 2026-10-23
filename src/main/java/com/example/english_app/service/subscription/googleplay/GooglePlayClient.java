package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.config.GooglePlayProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.auth.oauth2.GoogleCredentials;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Calls the Google Play Developer API (androidpublisher v3) with the configured service account. */
@Component
@Slf4j
public class GooglePlayClient {

    private static final String SCOPE = "https://www.googleapis.com/auth/androidpublisher";
    /** Statuses meaning the token does not exist, belongs to another app, or is malformed. */
    private static final Set<HttpStatus> INVALID_PURCHASE_STATUSES =
            Set.of(HttpStatus.BAD_REQUEST, HttpStatus.NOT_FOUND, HttpStatus.GONE);

    private final GooglePlayProperties properties;
    private final RestClient restClient;
    private GoogleCredentials credentials;

    public GooglePlayClient(GooglePlayProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.baseUrl(properties.getApiBaseUrl()).build();
    }

    /** purchases.subscriptionsv2.get */
    public GooglePlaySubscription getSubscription(String purchaseToken) {
        try {
            JsonNode body = restClient.get()
                    .uri("/androidpublisher/v3/applications/{packageName}/purchases/subscriptionsv2/tokens/{token}",
                            properties.getPackageName(), purchaseToken)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null) {
                throw new AppException(ErrorCode.IAP_STORE_UNAVAILABLE);
            }
            return GooglePlaySubscription.from(body);
        } catch (HttpClientErrorException e) {
            if (INVALID_PURCHASE_STATUSES.contains(HttpStatus.resolve(e.getStatusCode().value()))) {
                log.info("Google Play rejected purchase token: status={}", e.getStatusCode());
                throw new AppException(ErrorCode.IAP_INVALID_PURCHASE);
            }
            throw unavailable(e);
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    /** purchases.subscriptions.acknowledge; required within 3 days of the first purchase or Google refunds it. */
    public void acknowledge(String productId, String purchaseToken) {
        try {
            restClient.post()
                    .uri("/androidpublisher/v3/applications/{packageName}/purchases/subscriptions/{productId}"
                                    + "/tokens/{token}:acknowledge",
                            properties.getPackageName(), productId, purchaseToken)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of())
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    /**
     * purchases.subscriptions.cancel: turns auto-renewal off; the user keeps access until the paid period ends.
     * A token Google no longer knows or can no longer cancel (expired, already cancelled) has nothing to stop.
     */
    public void cancel(String productId, String purchaseToken) {
        try {
            restClient.post()
                    .uri("/androidpublisher/v3/applications/{packageName}/purchases/subscriptions/{productId}"
                                    + "/tokens/{token}:cancel",
                            properties.getPackageName(), productId, purchaseToken)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException e) {
            if (INVALID_PURCHASE_STATUSES.contains(HttpStatus.resolve(e.getStatusCode().value()))) {
                log.info("Google Play subscription has nothing to cancel: status={}", e.getStatusCode());
                return;
            }
            throw unavailable(e);
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    private synchronized String accessToken() {
        try {
            if (credentials == null) {
                credentials = loadCredentials().createScoped(List.of(SCOPE));
            }
            credentials.refreshIfExpired();
            return credentials.getAccessToken().getTokenValue();
        } catch (IOException e) {
            throw unavailable(e);
        }
    }

    private GoogleCredentials loadCredentials() throws IOException {
        String json = properties.getCredentialsJson();
        if (json != null && !json.isBlank()) {
            try (InputStream in = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))) {
                return GoogleCredentials.fromStream(in);
            }
        }
        String path = properties.getCredentialsPath();
        if (path != null && !path.isBlank()) {
            try (InputStream in = new FileInputStream(path)) {
                return GoogleCredentials.fromStream(in);
            }
        }
        throw new IOException("google-play.credentials-json / credentials-path is not configured");
    }

    private static AppException unavailable(Exception cause) {
        log.warn("Google Play Developer API call failed: {}", cause.getMessage());
        return new AppException(ErrorCode.IAP_STORE_UNAVAILABLE);
    }
}
