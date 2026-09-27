package com.example.english_app.security.oauth2;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OAuth2FailureHandlerTest {

    @Mock
    private OAuth2Metrics metrics;

    private OAuth2FailureHandler handler;

    @BeforeEach
    void setUp() {
        OAuth2ClientProperties properties = new OAuth2ClientProperties();
        properties.setLegacyPostLoginUri("https://legacy.example.com/oauth2/redirect");
        properties.setAdminPostLoginUri("https://admin.example.com/oauth2/redirect");
        properties.setFlutterPostLoginUri("englishapp://oauth2/redirect");
        handler = new OAuth2FailureHandler(properties, metrics);
    }

    @Test
    void knownAdminFailureRedirectsToAdminOnly() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/login/oauth2/code/google-admin");
        MockHttpServletResponse response = new MockHttpServletResponse();
        OAuth2AuthenticationException exception = new OAuth2AuthenticationException(
                new OAuth2Error("admin_role_required"));

        handler.onAuthenticationFailure(request, response, exception);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("https://admin.example.com/oauth2/redirect?error=admin_role_required");
        verify(metrics).loginFailed(OAuth2ClientType.ADMIN_WEB, "admin_role_required");
    }

    @Test
    void providerDetailsAreNotLeakedToClient() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/login/oauth2/code/google-flutter");
        MockHttpServletResponse response = new MockHttpServletResponse();
        OAuth2AuthenticationException exception = new OAuth2AuthenticationException(
                new OAuth2Error("provider_internal_error", "sensitive details", null));

        handler.onAuthenticationFailure(request, response, exception);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("englishapp://oauth2/redirect?error=oauth2_authentication_failed");
        verify(metrics).loginFailed(OAuth2ClientType.FLUTTER, "oauth2_authentication_failed");
    }
}
