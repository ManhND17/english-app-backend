package com.example.english_app.security.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

@Slf4j
@Configuration
public class JwtConfig {

    /** Bean name of the decoder that also accepts refresh tokens (used only by {@code TokenService}). */
    public static final String ANY_TOKEN_DECODER = "anyTokenDecoder";

    static final String ACCESS_TOKEN_TYPE = "access";

    private final KeyPair keyPair;
    private final String issuer;

    /**
     * {@code privateKeyPem}: the RSA signing key (PKCS#8 PEM, env {@code JWT_PRIVATE_KEY}); the public key is derived
     * from it. With a fixed key, tokens survive restarts and deploys and every instance accepts the tokens of the
     * others. Without one, a throw-away key is generated (local runs only): every restart then logs everybody out.
     */
    public JwtConfig(@Value("${jwt.issuer}") String issuer, @Value("${jwt.private-key:}") String privateKeyPem) {
        this.issuer = issuer;
        if (privateKeyPem == null || privateKeyPem.isBlank()) {
            log.warn("JWT_PRIVATE_KEY is not set: using a temporary signing key, every restart logs all users out");
            this.keyPair = generateKeyPair();
            return;
        }
        KeyPair configured;
        try {
            configured = parsePrivateKey(privateKeyPem);
        } catch (IllegalStateException e) {
            // A bad app setting must not take the whole API down: run with a temporary key and say so loudly.
            log.error("JWT_PRIVATE_KEY is set but unusable ({}): using a temporary signing key until it is fixed",
                    e.getMessage());
            configured = generateKeyPair();
        }
        this.keyPair = configured;
    }

    /**
     * Reads a PKCS#8 RSA private key (PEM, with or without the header lines, line breaks written as {@code \n} allowed
     * since app settings are single-line, surrounding quotes ignored) and derives its public key.
     */
    static KeyPair parsePrivateKey(String pem) {
        if (pem.contains("BEGIN RSA PRIVATE KEY")) {
            throw new IllegalStateException("JWT_PRIVATE_KEY is PKCS#1 (BEGIN RSA PRIVATE KEY); convert it with "
                    + "'openssl pkcs8 -topk8 -nocrypt -in key.pem -out key-pkcs8.pem'");
        }
        String base64 = pem.replace("\\n", "")
                .replaceAll("-----(BEGIN|END) [A-Z ]*PRIVATE KEY-----", "")
                .replaceAll("[\\s\"']", "");
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            PrivateKey privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
            if (!(privateKey instanceof RSAPrivateCrtKey crt)) {
                throw new IllegalStateException("JWT_PRIVATE_KEY must be an RSA private key in PKCS#8 format");
            }
            PublicKey publicKey = factory.generatePublic(new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
            return new KeyPair(publicKey, privateKey);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException("JWT_PRIVATE_KEY is not a valid PKCS#8 RSA private key (PEM)", e);
        }
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    // 1. Tạo Token
    @Bean
    public JwtEncoder jwtEncoder() {
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();

        RSAKey rsaKey;
        try {
            // Key id derived from the key itself, so it stays the same across restarts.
            rsaKey = new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyIDFromThumbprint()
                    .build();
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot build the JWT signing key", e);
        }

        JWKSource<SecurityContext> jwkSource = new ImmutableJWKSet<>(new JWKSet(rsaKey));
        return new NimbusJwtEncoder(jwkSource);
    }

    /**
     * Decoder of the API (resource server): signature, expiry, our issuer, and only access tokens. Without the type
     * check a 7-day refresh token was accepted as a bearer token on every endpoint.
     */
    @Bean
    @Primary
    public JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = baseDecoder();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), accessTokenOnly()));
        return decoder;
    }

    /** Signature, expiry and issuer, any token type: for the refresh flow, which checks the type itself. */
    @Bean(ANY_TOKEN_DECODER)
    public JwtDecoder anyTokenDecoder() {
        NimbusJwtDecoder decoder = baseDecoder();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    private NimbusJwtDecoder baseDecoder() {
        return NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic()).build();
    }

    static OAuth2TokenValidator<Jwt> accessTokenOnly() {
        OAuth2Error error = new OAuth2Error("invalid_token", "Only access tokens are accepted", null);
        return jwt -> ACCESS_TOKEN_TYPE.equals(jwt.getClaimAsString("type"))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }
}
