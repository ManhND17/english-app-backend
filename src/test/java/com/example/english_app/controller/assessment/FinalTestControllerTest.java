package com.example.english_app.controller.assessment;

import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.assessment.FinalTestCompleteResponse;
import com.example.english_app.dto.response.assessment.FinalTestEligibilityResponse;
import com.example.english_app.dto.response.assessment.FinalTestSkipResponse;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.assessment.FinalTestService;
import com.example.english_app.service.onboarding.PronunciationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FinalTestControllerTest {

    private FinalTestService finalTestService;
    private PronunciationService pronunciationService;
    private FinalTestController controller;

    @BeforeEach
    void setUp() {
        finalTestService = mock(FinalTestService.class);
        pronunciationService = mock(PronunciationService.class);
        controller = new FinalTestController(finalTestService, pronunciationService);
    }

    @Test
    void eligibility_usesAuthenticatedStudentAndDisablesCaching() {
        FinalTestEligibilityResponse expected = FinalTestEligibilityResponse.builder()
                .eligible(true)
                .roadmapVersion(2)
                .build();
        when(finalTestService.eligibility(7L)).thenReturn(expected);

        var response = controller.eligibility(authentication(7L));

        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isEqualTo(expected);
        verify(finalTestService).eligibility(7L);
    }

    @Test
    void startNextQuestionSubmitCompleteAndSkip_delegateWithAuthenticatedUserId() {
        JwtAuthenticationToken auth = authentication(7L);
        PlacementQuestionResponse question = PlacementQuestionResponse.builder()
                .sessionId(500L)
                .totalQuestions(25)
                .build();
        when(finalTestService.start(7L)).thenReturn(question);
        when(finalTestService.nextQuestion(500L, 7L)).thenReturn(question);

        PlacementAnswerRequest answerRequest = new PlacementAnswerRequest(
                UUID.randomUUID(), 500L, 12L, "B", 1500);
        when(finalTestService.submitAnswer(7L, answerRequest)).thenReturn(question);

        FinalTestCompleteResponse completeResponse = FinalTestCompleteResponse.builder()
                .assessmentId(91L)
                .overallCefr("B1")
                .skills(List.of())
                .build();
        when(finalTestService.complete(500L, 7L)).thenReturn(completeResponse);

        FinalTestSkipResponse skipResponse = FinalTestSkipResponse.builder().assessmentId(92L).build();
        when(finalTestService.skip(7L)).thenReturn(skipResponse);

        assertThat(controller.start(auth).getBody().getData()).isSameAs(question);
        assertThat(controller.nextQuestion(auth, 500L).getBody().getData()).isSameAs(question);
        assertThat(controller.submitAnswer(auth, answerRequest).getBody().getData()).isSameAs(question);
        assertThat(controller.complete(auth, 500L).getBody().getData()).isSameAs(completeResponse);
        assertThat(controller.skip(auth).getBody().getData()).isSameAs(skipResponse);
    }

    @Test
    void submitPronunciationAnswer_validatesAudioAndForwardsFinalPurpose() {
        JwtAuthenticationToken auth = authentication(7L);
        UUID submissionId = UUID.randomUUID();
        MockMultipartFile emptyAudio = new MockMultipartFile("audioFile", "empty.wav", "audio/wav", new byte[0]);

        assertThatThrownBy(() -> controller.submitPronunciationAnswer(auth, 500L, 15L, submissionId, emptyAudio))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.AUDIO_EMPTY_OR_CORRUPT));

        MockMultipartFile validAudio = new MockMultipartFile("audioFile", "voice.wav", "audio/wav", new byte[]{1, 2, 3});
        PlacementPronunciationAnswerResponse expected = PlacementPronunciationAnswerResponse.builder()
                .sessionId(500L)
                .submittedQuestionId(15L)
                .build();
        when(pronunciationService.submitPronunciationWithProgression(
                7L, 500L, 15L, submissionId, validAudio, TestPurpose.FINAL))
                .thenReturn(expected);

        var response = controller.submitPronunciationAnswer(auth, 500L, 15L, submissionId, validAudio);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isSameAs(expected);
    }

    @Test
    void missingJwtUserId_throwsUnauthorized() {
        Jwt jwtWithoutUserId = new Jwt(
                "token", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "none"), Map.of("sub", "student"));
        JwtAuthenticationToken auth = new JwtAuthenticationToken(jwtWithoutUserId);

        assertThatThrownBy(() -> controller.eligibility(auth))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    private JwtAuthenticationToken authentication(Long userId) {
        Jwt jwt = new Jwt(
                "token", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "none"), Map.of("sub", "student", "userId", userId));
        return new JwtAuthenticationToken(jwt);
    }
}

