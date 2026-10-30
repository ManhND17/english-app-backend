package com.example.english_app.service.onboarding;

import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.assessment.CatSessionService;
import com.example.english_app.service.assessment.PronunciationSubmissionPreparation;
import com.example.english_app.service.audio.AudioAssessmentPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PronunciationService {

    private final AudioAssessmentPort audioAssessmentPort;
    private final PlacementTestService placementTestService;
    private final CatSessionService catSessionService;
    private final PronunciationSubmissionClaimService claimService;

    public PlacementPronunciationAnswerResponse submitPronunciationWithProgression(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            MultipartFile audioFile) {
        return submitPronunciationWithProgression(
                userId, sessionId, questionId, submissionId, audioFile, TestPurpose.PLACEMENT);
    }

    public PlacementPronunciationAnswerResponse submitPronunciationWithProgression(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            MultipartFile audioFile,
            TestPurpose purpose) {
        byte[] audioBytes = readAudioBytes(audioFile);
        String requestHash = PlacementSubmissionHasher.pronunciation(sessionId, questionId, audioBytes);
        PronunciationSubmissionPreparation preparation = prepareSubmission(
                userId, sessionId, questionId, submissionId, requestHash, purpose);
        if (preparation.replayResponse() != null) {
            return preparation.replayResponse();
        }
        String referenceText = preparation.referenceText();

        claimService.claim(sessionId, questionId, submissionId, requestHash);
        try {
            // External network call intentionally runs outside a database transaction.
            PronunciationScoreResult result = audioAssessmentPort.assess(audioBytes, referenceText);
            log.info("Pronunciation assessed: userId={}, sessionId={}, questionId={}, purpose={}, status={}, score={}",
                    userId, sessionId, questionId, purpose,
                    result != null ? result.getStatus() : "NULL",
                    result != null ? result.getOverallScore() : null);

            if (result == null
                    || !"SCORED".equals(result.getStatus())
                    || result.getOverallScore() == null) {
                throw ErrorCode.PRONUNCIATION_UNAVAILABLE.toException();
            }

            PlacementPronunciationAnswerResponse response = recordAssessment(
                    userId, sessionId, questionId, submissionId, requestHash, result, purpose);
            claimService.complete(sessionId, submissionId, requestHash);
            return response;
        } catch (RuntimeException exception) {
            // Releasing the claim lets the same submissionId retry after transient provider failures.
            claimService.release(sessionId, submissionId, requestHash);
            throw exception;
        }
    }

    private PronunciationSubmissionPreparation prepareSubmission(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash,
            TestPurpose purpose) {
        if (purpose == TestPurpose.FINAL) {
            return catSessionService.preparePronunciationSubmission(
                    userId, sessionId, questionId, submissionId, requestHash, TestPurpose.FINAL, null);
        }
        return placementTestService.preparePronunciationSubmission(
                userId, sessionId, questionId, submissionId, requestHash);
    }

    private PlacementPronunciationAnswerResponse recordAssessment(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash,
            PronunciationScoreResult result,
            TestPurpose purpose) {
        if (purpose == TestPurpose.FINAL) {
            return catSessionService.recordPronunciationAssessment(
                    userId, sessionId, questionId, submissionId, requestHash, result, TestPurpose.FINAL, null);
        }
        return placementTestService.recordPronunciationAssessment(
                userId, sessionId, questionId, submissionId, requestHash, result);
    }

    private byte[] readAudioBytes(MultipartFile audioFile) {
        if (audioFile == null || audioFile.isEmpty()) {
            throw ErrorCode.AUDIO_PROCESSING_FAILED.toException();
        }
        try {
            return audioFile.getBytes();
        } catch (IOException e) {
            log.error("Failed to read audio file bytes", e);
            throw ErrorCode.AUDIO_PROCESSING_FAILED.toException();
        }
    }
}
