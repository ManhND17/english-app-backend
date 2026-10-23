package com.example.english_app.security.filter;

import com.example.english_app.exception.ApiErrorWriter;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.auth.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActiveAccountFilterTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private FilterChain filterChain;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void activeAccountContinuesFilterChain() throws Exception {
        authenticate(42L);
        when(userRepository.findActiveTokenVersion(42L)).thenReturn(Optional.of(0));
        ActiveAccountFilter filter = filter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void inactiveAccountIsRejectedImmediately() throws Exception {
        authenticate(42L);
        when(userRepository.findActiveTokenVersion(42L)).thenReturn(Optional.empty());
        ActiveAccountFilter filter = filter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"code\":1002");
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void tokenIssuedBeforeAPasswordChangeIsRevoked() throws Exception {
        authenticate(42L, 1);
        when(userRepository.findActiveTokenVersion(42L)).thenReturn(Optional.of(2));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter().doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"code\":1004");
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void tokenOfTheCurrentVersionIsAccepted() throws Exception {
        authenticate(42L, 2);
        when(userRepository.findActiveTokenVersion(42L)).thenReturn(Optional.of(2));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter().doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void inactiveAccountMayRetryOnlyTheDeletionEndpoint() throws Exception {
        authenticate(42L);
        ActiveAccountFilter filter = filter();
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", "/api/v1/users/me/deletion-request");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(userRepository, never()).findActiveTokenVersion(42L);
    }

    private ActiveAccountFilter filter() {
        return new ActiveAccountFilter(userRepository, new ApiErrorWriter(new ObjectMapper().findAndRegisterModules()));
    }

    /** A token from before token versions existed (no claim): version 0. */
    private void authenticate(Long userId) {
        authenticate(userId, null);
    }

    private void authenticate(Long userId, Integer tokenVersion) {
        Instant now = Instant.now();
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("student@example.com")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("userId", userId);
        if (tokenVersion != null) {
            builder.claim(TokenService.TOKEN_VERSION_CLAIM, tokenVersion);
        }
        Jwt jwt = builder.build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt,
                java.util.List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
    }
}
