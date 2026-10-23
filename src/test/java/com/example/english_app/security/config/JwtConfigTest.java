package com.example.english_app.security.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtConfigTest {

    private static final String ISSUER = "english-app-test";

    private final JwtConfig config = new JwtConfig(ISSUER, "");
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

    @Test
    void aConfiguredKeyIsSharedAcrossRestartsAndInstances() throws Exception {
        String pem = pem();
        JwtConfig before = new JwtConfig(ISSUER, pem);
        JwtConfig after = new JwtConfig(ISSUER, pem.replace("\n", "\\n")); // as a single-line app setting

        String issued = token(before.jwtEncoder(), "access", ISSUER);

        assertEquals("teacher@example.com", after.jwtDecoder().decode(issued).getSubject());
    }

    @Test
    void aTemporaryKeyDoesNotSurviveARestart() {
        String issued = token("access", ISSUER);

        assertThrows(JwtException.class, () -> new JwtConfig(ISSUER, "").jwtDecoder().decode(issued));
    }

    @Test
    void anInvalidKeyKeepsTheApiUpWithATemporaryKey() {
        JwtConfig config = new JwtConfig(ISSUER, "not-a-key");

        assertEquals("teacher@example.com",
                config.jwtDecoder().decode(token(config.jwtEncoder(), "access", ISSUER)).getSubject());
        assertThrows(IllegalStateException.class, () -> JwtConfig.parsePrivateKey("not-a-key"));
    }

    @Test
    void aQuotedKeyIsAccepted() throws Exception {
        String pem = pem();
        JwtConfig quoted = new JwtConfig(ISSUER, "\"" + pem.replace("\n", "\\n") + "\"");

        assertEquals("teacher@example.com",
                new JwtConfig(ISSUER, pem).jwtDecoder().decode(token(quoted.jwtEncoder(), "access", ISSUER)).getSubject());
    }

    private static String pem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes())
                .encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----\n";
    }

    private String token(String type, String issuer) {
        return token(encoder, type, issuer);
    }

    private static String token(JwtEncoder encoder, String type, String issuer) {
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
