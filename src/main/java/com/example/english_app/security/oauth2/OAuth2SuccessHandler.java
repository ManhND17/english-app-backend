package com.example.english_app.security.oauth2;

import com.example.english_app.entity.user.User;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
@Slf4j
public class OAuth2SuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final OAuth2ExchangeTicketService exchangeTicketService;
    private final OAuth2ClientProperties properties;
    private final OAuth2Metrics metrics;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        CustomOAuth2User oAuth2User = (CustomOAuth2User) authentication.getPrincipal();
        User user = oAuth2User.getUser();
        OAuth2ClientType clientType = resolveClientType(authentication);
        String redirectUri = properties.getPostLoginUri();

        if (clientType == null) {
            metrics.loginFailed(OAuth2ClientType.FLUTTER, "unsupported_oauth2_client");
            log.error("OAuth2 success received from an unsupported client registration");
            clearServerSideSession(request);
            redirect(request, response, redirectUri, "error", "oauth2_authentication_failed");
            return;
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            clearServerSideSession(request);
            redirect(request, response, redirectUri, "error", "account_locked");
            return;
        }

        String oneTimeCode;
        try {
            oneTimeCode = exchangeTicketService.issue(user.getId());
        } catch (RuntimeException exception) {
            metrics.loginFailed(clientType, "exchange_ticket_unavailable");
            log.error("OAuth2 exchange ticket could not be issued: client={}, userId={}",
                    clientType, user.getId(), exception);
            clearServerSideSession(request);
            redirect(request, response, redirectUri, "error", "exchange_ticket_unavailable");
            return;
        }
        metrics.loginSucceeded(clientType);
        log.info("OAuth2 login succeeded: client={}, userId={}", clientType, user.getId());
        clearServerSideSession(request);
        redirect(request, response, redirectUri, "code", oneTimeCode);
    }

    private OAuth2ClientType resolveClientType(Authentication authentication) {
        if (!(authentication instanceof OAuth2AuthenticationToken token)) {
            return null;
        }
        return OAuth2ClientType.fromRegistrationId(token.getAuthorizedClientRegistrationId())
                .orElse(null);
    }

    private void clearServerSideSession(HttpServletRequest request) {
        clearAuthenticationAttributes(request);
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private void redirect(
            HttpServletRequest request,
            HttpServletResponse response,
            String baseUri,
            String parameter,
            String value) throws IOException {
        String redirectUrl = UriComponentsBuilder
                .fromUriString(baseUri)
                .queryParam(parameter, value)
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUriString();
        getRedirectStrategy().sendRedirect(request, response, redirectUrl);
    }
}
