package com.example.english_app.controller;

import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.security.oauth2.OAuth2ClientType;
import com.example.english_app.service.auth.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerOAuth2ContractTest {

    private AuthService authService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService)).build();
    }

    @Test
    void jsonExchangeRequiresAndBindsClientType() throws Exception {
        AuthResponse response = AuthResponse.builder()
                .accessToken("access")
                .refreshToken("refresh")
                .loginClient("FLUTTER")
                .build();
        when(authService.exchangeOauth2Code("one-time-code", OAuth2ClientType.FLUTTER))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"one-time-code","client":"FLUTTER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.loginClient").value("FLUTTER"));

        verify(authService).exchangeOauth2Code("one-time-code", OAuth2ClientType.FLUTTER);
    }

    @Test
    void legacyQueryExchangeRemainsAvailableDuringMigration() throws Exception {
        when(authService.exchangeOauth2Code("legacy-code", OAuth2ClientType.LEGACY))
                .thenReturn(AuthResponse.builder().accessToken("access").build());

        mockMvc.perform(post("/api/v1/auth/oauth2/exchange")
                        .queryParam("code", "legacy-code"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));

        verify(authService).exchangeOauth2Code("legacy-code", OAuth2ClientType.LEGACY);
    }

    @Test
    void modernExchangeRejectsMissingClient() throws Exception {
        mockMvc.perform(post("/api/v1/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"one-time-code"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
