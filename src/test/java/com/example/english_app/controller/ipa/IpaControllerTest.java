package com.example.english_app.controller.ipa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.audio.IpaTtsService;
import com.example.english_app.service.ipa.IpaPronunciationService;
import com.example.english_app.service.ipa.IpaService;

@ExtendWith(MockitoExtension.class)
class IpaControllerTest {

    @Mock private IpaService ipaService;
    @Mock private IpaPronunciationService ipaPronunciationService;
    @Mock private IpaTtsService ipaTtsService;

    @InjectMocks
    private IpaController controller;

    @Test
    void streamTts_delegatesToServiceWithExtractedUserId() {
        Authentication auth = mock(Authentication.class);
        Jwt jwt = mock(Jwt.class);
        when(auth.getPrincipal()).thenReturn(jwt);
        when(jwt.getClaim("userId")).thenReturn(42L);

        byte[] audio = new byte[] { 1, 2, 3 };
        when(ipaTtsService.streamTts(42L, "cat", "WORD", "MALE")).thenReturn(audio);

        ResponseEntity<byte[]> response = controller.streamTts("cat", "WORD", "MALE", auth);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(audio);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo("audio/mpeg");
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("private, max-age=86400");
        verify(ipaTtsService).streamTts(42L, "cat", "WORD", "MALE");
    }

    @Test
    void streamTts_rejectsUnauthenticatedRequest() {
        assertThatThrownBy(() -> controller.streamTts("cat", "WORD", "MALE", null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void streamTts_rejectsAuthenticationWithoutJwtPrincipal() {
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn("anonymousUser");

        assertThatThrownBy(() -> controller.streamTts("cat", "WORD", "MALE", auth))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void streamTts_rejectsJwtWithoutUserIdClaim() {
        Authentication auth = mock(Authentication.class);
        Jwt jwt = mock(Jwt.class);
        when(auth.getPrincipal()).thenReturn(jwt);
        when(jwt.getClaim("userId")).thenReturn(null);

        assertThatThrownBy(() -> controller.streamTts("cat", "WORD", "MALE", auth))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }
}
