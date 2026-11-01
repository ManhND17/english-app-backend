package com.example.english_app.controller.auth;

import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.exception.GlobalExceptionHandler;
import com.example.english_app.service.auth.AuthService;
import com.example.english_app.service.auth.PasswordResetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The refresh token travels in the JSON body; the old query parameter still works for apps built before. */
@ExtendWith(MockitoExtension.class)
class AuthControllerRefreshTokenContractTest {

    @Mock private AuthService authService;
    @Mock private PasswordResetService passwordResetService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, passwordResetService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void refreshReadsTheTokenFromTheBody() throws Exception {
        when(authService.refreshToken("body-token")).thenReturn(AuthResponse.builder().accessToken("new-access").build());

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"body-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("new-access"));
    }

    @Test
    void refreshStillAcceptsTheOldQueryParameter() throws Exception {
        when(authService.refreshToken("query-token")).thenReturn(AuthResponse.builder().accessToken("new-access").build());

        mockMvc.perform(post("/api/v1/auth/refresh-token").param("refreshToken", "query-token"))
                .andExpect(status().isOk());
    }

    @Test
    void theBodyWinsOverTheQueryParameter() throws Exception {
        when(authService.refreshToken("body-token")).thenReturn(AuthResponse.builder().build());

        mockMvc.perform(post("/api/v1/auth/refresh-token").param("refreshToken", "query-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"body-token\"}"))
                .andExpect(status().isOk());
        verify(authService, never()).refreshToken("query-token");
    }

    @Test
    void aMissingTokenIsABadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh-token").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verify(authService, never()).refreshToken(anyString());
    }

    @Test
    void logoutReadsTheTokenFromTheBody() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"body-token\"}"))
                .andExpect(status().isOk());
        verify(authService).logout("body-token");
    }

    @Test
    void logoutStillAcceptsTheOldQueryParameter() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout").param("refreshToken", "query-token"))
                .andExpect(status().isOk());
        verify(authService).logout("query-token");
    }
}
