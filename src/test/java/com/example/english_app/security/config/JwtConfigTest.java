package com.example.english_app.security.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtConfigTest {

    private static final String ISSUER = "english-app-test";

    private final JwtConfig config = new JwtConfig(ISSUER);
    private final JwtEncoder encoder = config.jwtEncoder();
    private final JwtDecoder apiDecoder = config.jwtDecoder();
    private final JwtDecoder anyTokenDecoder = config.anyTokenDecoder();

    @Test
    void apiAcceptsAnAccessToken() {
        assertEquals("teacher@example.com", apiDecoder.decode(token("access", ISSUER)).getSubject());
    }

    @Test
    void apiRejectsARefreshTokenUsedAsBearer() {
        assertThrows(JwtValidationException.class, () -> apiDecoder.decode(token("refresh", ISSUER)));
    }

    @Test
    void apiRejectsATokenWithoutType() {
        assertThrows(JwtValidationException.class, () -> apiDecoder.decode(token(null, ISSUER)));
    }

    @Test
    void apiRejectsAnotherIssuer() {
        assertThrows(JwtValidationException.class, () -> apiDecoder.decode(token("access", "someone-else")));
    }

    @Test
    void refreshFlowStillReadsRefreshTokens() {
        assertEquals("refresh", anyTokenDecoder.decode(token("refresh", ISSUER)).getClaimAsString("type"));
        assertThrows(JwtValidationException.class, () -> anyTokenDecoder.decode(token("refresh", "someone-else")));
    }

    private String token(String type, String issuer) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .subject("teacher@example.com");
        if (type != null) {
            claims.claim("type", type);
        }
        return encoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    }
}
