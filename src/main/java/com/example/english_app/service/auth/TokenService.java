package com.example.english_app.service.auth;

import com.example.english_app.entity.user.User;
import com.example.english_app.security.config.JwtConfig;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class TokenService {

    /** Claim holding {@link User#getTokenVersion()} at issue time. */
    public static final String TOKEN_VERSION_CLAIM = "tokenVersion";

    @Value("${jwt.issuer}")
    private String issuer;

    @Value("${jwt.access-token-expiration}")
    private long accessTokenExpiration;

    @Value("${jwt.refresh-token-expiration}")
    private long refreshTokenExpiration;

    private final JwtEncoder jwtEncoder;
    /** Accepts access and refresh tokens alike: the refresh flow checks the type itself. */
    private final JwtDecoder jwtDecoder;

    public TokenService(JwtEncoder jwtEncoder, @Qualifier(JwtConfig.ANY_TOKEN_DECODER) JwtDecoder jwtDecoder) {
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(accessTokenExpiration))
                .subject(user.getEmail())
                .claim("type", "access")
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .claim(TOKEN_VERSION_CLAIM, tokenVersion(user))
                .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(claims))
                .getTokenValue();
    }

    public String generateRefreshToken(User user) {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(refreshTokenExpiration))
                .subject(user.getEmail())
                .claim("type", "refresh")
                .claim("userId", user.getId())
                .claim(TOKEN_VERSION_CLAIM, tokenVersion(user))
                .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(claims))
                .getTokenValue();
    }

    public String getEmailFromToken(String token) {
        return jwtDecoder.decode(token).getSubject();
    }

    public Long getUserId(String token) {
        Number userId = jwtDecoder.decode(token).getClaim("userId");
        return userId != null ? userId.longValue() : null;
    }

    public int getTokenVersion(String token) {
        return tokenVersion(jwtDecoder.decode(token));
    }

    /** Tokens issued before versions existed have no claim: version 0, the initial one. */
    public static int tokenVersion(Jwt jwt) {
        Number version = jwt.getClaim(TOKEN_VERSION_CLAIM);
        return version != null ? version.intValue() : 0;
    }

    private static int tokenVersion(User user) {
        return user.getTokenVersion() != null ? user.getTokenVersion() : 0;
    }

    public String getRole(String token) {
        return jwtDecoder.decode(token).getClaim("role");
    }

    public boolean isAccessToken(String token) {
        return "access".equals(jwtDecoder.decode(token).getClaim("type"));
    }

    public boolean isRefreshToken(String token) {
        return "refresh".equals(jwtDecoder.decode(token).getClaim("type"));
    }

    public boolean isTokenValid(String token) {
        try {
            Jwt jwt = jwtDecoder.decode(token);
            return jwt.getExpiresAt() != null
                    && jwt.getExpiresAt().isAfter(Instant.now());
        } catch (Exception e) {
            return false;
        }
    }
}