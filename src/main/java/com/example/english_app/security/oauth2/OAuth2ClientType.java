package com.example.english_app.security.oauth2;

import java.util.Arrays;
import java.util.Optional;

public enum OAuth2ClientType {
    ADMIN_WEB("google-admin"),
    FLUTTER("google-flutter"),
    LEGACY("google");

    private final String registrationId;

    OAuth2ClientType(String registrationId) {
        this.registrationId = registrationId;
    }

    public String getRegistrationId() {
        return registrationId;
    }

    public static Optional<OAuth2ClientType> fromRegistrationId(String registrationId) {
        return Arrays.stream(values())
                .filter(client -> client.registrationId.equals(registrationId))
                .findFirst();
    }

    public static OAuth2ClientType fromRegistrationIdOrLegacy(String registrationId) {
        return fromRegistrationId(registrationId).orElse(LEGACY);
    }
}
