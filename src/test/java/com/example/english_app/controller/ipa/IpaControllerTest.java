package com.example.english_app.controller.ipa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.multipart.MultipartFile;

import com.example.english_app.annotation.RateLimitedAi;
import com.example.english_app.aspect.RateLimitAspect;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.ipa.PronunciationResultResponse;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.AiLimitHitStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.audio.IpaTtsService;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.ipa.IpaPronunciationService;
import com.example.english_app.service.ipa.IpaService;
import com.example.english_app.service.speaking.SpeakingQuotaIdentity;
import com.example.english_app.service.subscription.AiPlanLimits;

import jakarta.servlet.http.HttpServletRequest;

@ExtendWith(MockitoExtension.class)
class IpaControllerTest {

    @Mock private IpaService ipaService;
    @Mock private IpaPronunciationService ipaPronunciationService;
    @Mock private IpaTtsService ipaTtsService;

    @InjectMocks
    private IpaController controller;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void streamTts_delegatesToServiceWithExtractedUserId() {
        Authentication auth = jwtAuth(42L);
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

    @Test
    void practice_isProtectedByRateLimitedAiAndBlockedWhenQuotaExceeded() throws Exception {
        Method practiceMethod = IpaController.class.getMethod(
                "practice", Long.class, MultipartFile.class, Authentication.class);
        RateLimitedAi annotation = practiceMethod.getAnnotation(RateLimitedAi.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.idempotent()).isFalse();

        AiRateLimiterService rateLimiter = mock(AiRateLimiterService.class);
        UserRepository userRepository = mock(UserRepository.class);
        AiPlanLimits planLimits = mock(AiPlanLimits.class);
        RateLimitAspect aspect = new RateLimitAspect(
                rateLimiter,
                userRepository,
                planLimits,
                mock(HttpServletRequest.class),
                mock(SpeakingQuotaIdentity.class),
                mock(AiLimitHitStore.class));

        User student = User.builder().id(42L).email("student@example.com").build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("Student@Example.com", "", List.of()));
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(student));
        when(planLimits.of(student)).thenReturn(new AiPlanLimits.Limits(PlanName.BASIC, 10, 3, 10, null));
        when(rateLimiter.checkAndIncrementUsage("student@example.com", 10)).thenReturn(false);

        assertThatThrownBy(() -> aspect.checkRateLimit(mock(ProceedingJoinPoint.class), annotation))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.QUOTA_EXCEEDED));
    }

    @Test
    void practice_delegatesToPronunciationService() {
        Authentication auth = jwtAuth(42L);
        MultipartFile audio = mock(MultipartFile.class);
        PronunciationResultResponse expected = new PronunciationResultResponse(
                100L, 10L, (short) 1, (short) 85, "EXCELLENT", (short) 80, (short) 95, null, List.of());
        when(ipaPronunciationService.assess(42L, 10L, audio)).thenReturn(expected);

        ResponseEntity<ApiResponse<PronunciationResultResponse>> response =
                controller.practice(10L, audio, auth);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isEqualTo(expected);
        verify(ipaPronunciationService).assess(42L, 10L, audio);
    }

    @Test
    void getPracticeHistory_delegatesWithPaginationAndFilterParams() {
        Authentication auth = jwtAuth(42L);
        var pageData = com.example.english_app.dto.response.PageResponse.<com.example.english_app.dto.response.ipa.IpaPracticeHistoryResponse>builder()
                .currentPage(0)
                .pageSize(20)
                .totalPages(1)
                .totalElements(1)
                .content(List.of(com.example.english_app.dto.response.ipa.IpaPracticeHistoryResponse.builder()
                        .id(52L)
                        .word("ball")
                        .overallScore((short) 75)
                        .build()))
                .build();
        when(ipaService.getPracticeHistory(42L, (short) 10, 20L, 0, 20)).thenReturn(pageData);

        var response = controller.getPracticeHistory((short) 10, 20L, 0, 20, auth);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData().getTotalElements()).isEqualTo(1);
        verify(ipaService).getPracticeHistory(42L, (short) 10, 20L, 0, 20);
    }

    @Test
    void getPracticeHistoryDetail_delegatesToServiceWithAuthenticatedUser() {
        Authentication auth = jwtAuth(42L);
        var detail = com.example.english_app.dto.response.ipa.IpaPracticeHistoryDetailResponse.builder()
                .practiceId(52L)
                .word("ball")
                .overallScore((short) 75)
                .build();
        when(ipaService.getPracticeHistoryDetail(42L, 52L)).thenReturn(detail);

        var response = controller.getPracticeHistoryDetail(52L, auth);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData().getPracticeId()).isEqualTo(52L);
        verify(ipaService).getPracticeHistoryDetail(42L, 52L);
    }

    private static Authentication jwtAuth(Long userId) {
        Authentication auth = mock(Authentication.class);
        Jwt jwt = mock(Jwt.class);
        when(auth.getPrincipal()).thenReturn(jwt);
        when(jwt.getClaim("userId")).thenReturn(userId);
        return auth;
    }
}
