package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.SubmissionResultResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.enums.MinigameRoundStatus;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.ModuleType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.enums.PracticeType;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentReferenceServiceTest {
    @Mock private IpaExampleWordRepository wordRepository;
    @Mock private TopicRepository topicRepository;
    @Mock private SpeakingScenarioRepository scenarioRepository;
    @Mock private PronunciationPracticeLogRepository practiceRepository;
    @Mock private MinigameRoundRepository roundRepository;
    @Mock private SpeakingSessionRepository sessionRepository;
    @InjectMocks private AssignmentReferenceService service;

    @Test
    void acceptsIpaPracticeLogForPronunciationAssignment() {
        Assignment assignment = pronunciationAssignment(42L);
        when(practiceRepository.findById(8L)).thenReturn(Optional.of(practiceLog(42L)));

        assertDoesNotThrow(() -> service.validateResult(assignment, 7L, 8L));
    }

    @Test
    void rejectsPracticeLogOfAnotherWord() {
        Assignment assignment = pronunciationAssignment(42L);
        when(practiceRepository.findById(8L)).thenReturn(Optional.of(practiceLog(43L)));

        AppException error = assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 8L));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
    }

    @Test
    void vocabularyAssignmentNeverTakesASingleResult() {
        AppException error = assertThrows(AppException.class,
                () -> service.validateResult(vocabularyAssignment((short) 5), 7L, 11L));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verifyNoInteractions(roundRepository);
    }

    @Test
    void describesTheWordListFrozenAtSubmission() {
        JsonNode snapshot = new ObjectMapper().createObjectNode()
                .put("averageScore", 82.5).put("totalDurationSeconds", 410);
        AssignmentSubmission submission = submission(vocabularyAssignment((short) 5), null);
        submission.setResultSnapshot(snapshot);

        SubmissionResultResponse result = service.describeResult(submission).orElseThrow();

        assertEquals(83, result.getOverallScore());
        assertEquals(410, result.getDurationSeconds());
        assertSame(snapshot, result.getVocabularySnapshot());
        verifyNoInteractions(roundRepository);
    }

    @Test
    void describesAnOldVocabularySubmissionByItsRound() {
        when(roundRepository.findById(11L)).thenReturn(Optional.of(round((short) 5, MinigameRoundStatus.COMPLETED)));

        SubmissionResultResponse result = service.describeResult(submission(vocabularyAssignment((short) 5), 11L))
                .orElseThrow();

        assertEquals(80, result.getOverallScore());
        assertEquals(8, result.getCorrectCount());
        assertEquals(10, result.getTotalQuestions());
    }

    @Test
    void describesPronunciationResultScores() {
        when(practiceRepository.findById(8L)).thenReturn(Optional.of(practiceLog(42L)));

        SubmissionResultResponse result = service.describeResult(submission(pronunciationAssignment(42L), 8L))
                .orElseThrow();

        assertEquals(8L, result.getResultId());
        assertEquals(88, result.getOverallScore());
        assertEquals(70, result.getFluencyScore());
        assertNull(result.getTaskCompletionScore());
    }

    @Test
    void describeResultIsEmptyWhenResultWasRemoved() {
        Assignment speaking = Assignment.builder().id(5L).moduleType(ModuleType.SPEAKING).refId(3L).build();
        when(sessionRepository.findById(9L)).thenReturn(Optional.empty());

        assertTrue(service.describeResult(submission(speaking, 9L)).isEmpty());
    }

    private static AssignmentSubmission submission(Assignment assignment, Long resultRefId) {
        return AssignmentSubmission.builder().id(20L).assignment(assignment).resultRefId(resultRefId).build();
    }

    private Assignment vocabularyAssignment(short topicId) {
        return Assignment.builder().id(4L).moduleType(ModuleType.VOCABULARY).refId((long) topicId).build();
    }

    private MinigameRound round(short topicId, MinigameRoundStatus status) {
        return MinigameRound.builder().id(11L).student(User.builder().id(7L).build())
                .topic(Topic.builder().id(topicId).build()).status(status)
                .totalQuestions(10).correctCount(8).score((short) 80).xpEarned(40).durationSeconds(120).build();
    }

    private Assignment pronunciationAssignment(Long wordId) {
        return Assignment.builder().id(3L).moduleType(ModuleType.PRONUNCIATION).refId(wordId).build();
    }

    private PronunciationPracticeLog practiceLog(Long wordId) {
        return PronunciationPracticeLog.builder().id(8L).student(User.builder().id(7L).build())
                .practiceType(PracticeType.IPA_PHONEME).refId(wordId)
                .overallScore((short) 88).fluencyScore((short) 70).completenessScore((short) 90).build();
    }
}
