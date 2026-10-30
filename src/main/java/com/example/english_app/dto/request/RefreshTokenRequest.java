package com.example.english_app.dto.request;

/**
 * Body of POST /auth/refresh-token and /auth/logout. In the body, not the query string: a long-lived token in the
 * URL ends up in access and proxy logs.
 */
public record RefreshTokenRequest(String refreshToken) {
}
