package com.example.english_app.security.oauth2;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2SuccessHandlerTest {

    @Mock
    private OAuth2ExchangeTicketService ticketService;

    @Mock
    private OAuth2Metrics metrics;

    private OAuth2SuccessHandler handler;

    @BeforeEach
    void setUp() {
        OAuth2ClientProperties properties = new OAuth2ClientProperties();
        properties.setLegacyPostLoginUri("https://legacy.example.com/oauth2/redirect");
        properties.setAdminPostLoginUri("https://admin.example.com/oauth2/redirect");
        properties.setFlutterPostLoginUri("englishapp://oauth2/redirect");
        handler = new OAuth2SuccessHandler(ticketService, properties, metrics);
    }

    @Test
    void flutterRegistrationRedirectsOnlyToFlutterDeepLink() throws Exception {
        User user = User.builder()
                .id(7L)
                .email("student@example.com")
                .role(Role.STUDENT)
                .isActive(true)
                .build();
        CustomOAuth2User principal = new CustomOAuth2User(user, Map.of("sub", "google-1"));
        OAuth2AuthenticationToken authentication = new OAuth2AuthenticationToken(
                principal, principal.getAuthorities(), "google-flutter");
        when(ticketService.issue(7L, OAuth2ClientType.FLUTTER)).thenReturn("one-time-code");
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession oauthSession = (MockHttpSession) request.getSession();
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("englishapp://oauth2/redirect?code=one-time-code");
        assertThat(oauthSession.isInvalid()).isTrue();
        verify(ticketService).issue(7L, OAuth2ClientType.FLUTTER);
    }

    @Test
    void redisFailureReturnsStableClientErrorInsteadOfServerError() throws Exception {
        User user = User.builder()
                .id(7L)
                .email("student@example.com")
                .role(Role.STUDENT)
                .isActive(true)
                .build();
        CustomOAuth2User principal = new CustomOAuth2User(user, Map.of("sub", "google-1"));
        OAuth2AuthenticationToken authentication = new OAuth2AuthenticationToken(
                principal, principal.getAuthorities(), "google-flutter");
        when(ticketService.issue(7L, OAuth2ClientType.FLUTTER))
                .thenThrow(new IllegalStateException("Redis unavailable"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authentication);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("englishapp://oauth2/redirect?error=exchange_ticket_unavailable");
        verify(metrics).loginFailed(OAuth2ClientType.FLUTTER, "exchange_ticket_unavailable");
        verify(metrics, never()).loginSucceeded(OAuth2ClientType.FLUTTER);
    }
}
