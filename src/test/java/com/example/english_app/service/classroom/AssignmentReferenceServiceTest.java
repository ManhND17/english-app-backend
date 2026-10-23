package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.SubmissionResultResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.enums.MinigameRoundStatus;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.practice.SkillExerciseService;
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

import java.time.LocalDateTime;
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
    @Mock private SkillExerciseRepository exerciseRepository;
    @Mock private SkillExerciseAttemptRepository attemptRepository;
    @Mock private SkillExerciseService skillExerciseService;
    @Mock private com.example.english_app.repository.classroom.AssignmentSubmissionRepository submissionRepository;
    @InjectMocks private AssignmentReferenceService service;

    @Test
    void acceptsIpaPracticeLogForPronunciationAssignment() {
        Assignment assignment = pronunciationAssignment(42L);
        when(practiceRepository.findById(8L)).thenReturn(Optional.of(practiceLog(42L)));

        assertDoesNotThrow(() -> service.validateResult(assignment, 7L, 8L));
    }

    @Test
    void rejectsAPracticeDoneBeforeTheAssignment() {
        Assignment assignment = pronunciationAssignment(42L);
        PronunciationPracticeLog earlier = practiceLog(42L);
        earlier.setPracticedAt(assignment.getCreatedAt().minusDays(7));
        when(practiceRepository.findById(8L)).thenReturn(Optional.of(earlier));

        AppException error = assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 8L));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
    }

    @Test
    void rejectsAResultAlreadyHandedInForAnotherAssignment() {
        Assignment assignment = pronunciationAssignment(42L);
        when(submissionRepository.existsByStudentIdAndResultRefIdAndAssignmentModuleTypeAndAssignmentIdNot(
                7L, 8L, ModuleType.PRONUNCIATION, 3L)).thenReturn(true);

        AppException error = assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 8L));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verifyNoInteractions(practiceRepository);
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

    @Test
    void skillAssignmentTakesAPublishedExerciseOfTheSameSkill() {
        when(exerciseRepository.findById(12L)).thenReturn(Optional.of(exercise(PracticeSkill.READING,
                ExerciseStatus.PUBLISHED)));

        assertDoesNotThrow(() -> service.validateTarget(ModuleType.READING, 12L));
        AppException wrongSkill = assertThrows(AppException.class,
                () -> service.validateTarget(ModuleType.GRAMMAR, 12L));
        assertEquals(ErrorCode.INVALID_REQUEST, wrongSkill.getErrorCode());
    }

    @Test
    void draftOrArchivedExerciseCannotBeAssigned() {
        when(exerciseRepository.findById(12L)).thenReturn(Optional.of(exercise(PracticeSkill.READING,
                ExerciseStatus.ARCHIVED)));

        assertThrows(AppException.class, () -> service.validateTarget(ModuleType.READING, 12L));
    }

    @Test
    void skillAssignmentTakesOnlyTheStudentsAttemptSubmittedAfterItWasAssigned() {
        LocalDateTime assignedAt = LocalDateTime.of(2026, 10, 20, 8, 0);
        Assignment assignment = Assignment.builder().id(6L).moduleType(ModuleType.READING).refId(12L)
                .createdAt(assignedAt).build();
        when(attemptRepository.findById(501L)).thenReturn(Optional.of(attempt(7L, 12L, assignedAt.plusHours(1))));
        when(attemptRepository.findById(502L)).thenReturn(Optional.of(attempt(7L, 12L, assignedAt.minusDays(1))));
        when(attemptRepository.findById(503L)).thenReturn(Optional.of(attempt(8L, 12L, assignedAt.plusHours(1))));
        when(attemptRepository.findById(504L)).thenReturn(Optional.of(attempt(7L, 13L, assignedAt.plusHours(1))));
        when(attemptRepository.findFirstByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfterOrderBySubmittedAtAscIdAsc(
                12L, 7L, ExerciseAttemptStatus.SUBMITTED, assignedAt))
                .thenReturn(Optional.of(SkillExerciseAttempt.builder().id(501L).build()));

        assertDoesNotThrow(() -> service.validateResult(assignment, 7L, 501L));
        assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 502L));
        assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 503L));
        assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 504L));
    }

    @Test
    void aLaterRetakeOfTheAssignedExerciseCannotBeSubmitted() {
        LocalDateTime assignedAt = LocalDateTime.of(2026, 10, 20, 8, 0);
        Assignment assignment = Assignment.builder().id(6L).moduleType(ModuleType.READING).refId(12L)
                .createdAt(assignedAt).build();
        // 501: blank attempt to reveal the answers; 505: retake scoring 100 with them.
        when(attemptRepository.findById(505L)).thenReturn(Optional.of(attempt(7L, 12L, assignedAt.plusHours(2))));
        when(attemptRepository.findFirstByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfterOrderBySubmittedAtAscIdAsc(
                12L, 7L, ExerciseAttemptStatus.SUBMITTED, assignedAt))
                .thenReturn(Optional.of(SkillExerciseAttempt.builder().id(501L).build()));

        AppException error = assertThrows(AppException.class, () -> service.validateResult(assignment, 7L, 505L));

        assertEquals(ErrorCode.ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT, error.getErrorCode());
    }

    @Test
    void describesTheGradedAttemptOfASkillAssignment() {
        Assignment assignment = Assignment.builder().id(6L).moduleType(ModuleType.LISTENING).refId(12L).build();
        SkillExerciseResultResponse graded = SkillExerciseResultResponse.builder()
                .attemptId(501L).score((short) 67).correctCount((short) 4).totalCount((short) 6)
                .durationSeconds(412).build();
        when(skillExerciseService.submittedResult(501L)).thenReturn(Optional.of(graded));

        SubmissionResultResponse result = service.describeResult(submission(assignment, 501L)).orElseThrow();

        assertEquals(67, result.getOverallScore());
        assertEquals(4, result.getCorrectCount());
        assertEquals(6, result.getTotalQuestions());
        assertSame(graded, result.getSkillExerciseResult());
    }

    private static SkillExercise exercise(PracticeSkill skill, ExerciseStatus status) {
        return SkillExercise.builder().id(12L).skill(skill).status(status).build();
    }

    private static SkillExerciseAttempt attempt(Long studentId, Long exerciseId, LocalDateTime submittedAt) {
        return SkillExerciseAttempt.builder().student(User.builder().id(studentId).build())
                .exercise(SkillExercise.builder().id(exerciseId).build())
                .status(ExerciseAttemptStatus.SUBMITTED).submittedAt(submittedAt).build();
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
        return Assignment.builder().id(3L).moduleType(ModuleType.PRONUNCIATION).refId(wordId)
                .createdAt(java.time.LocalDateTime.now().minusDays(1)).build();
    }

    private PronunciationPracticeLog practiceLog(Long wordId) {
        return PronunciationPracticeLog.builder().id(8L).student(User.builder().id(7L).build())
                .practiceType(PracticeType.IPA_PHONEME).refId(wordId).practicedAt(java.time.LocalDateTime.now())
                .overallScore((short) 88).fluencyScore((short) 70).completenessScore((short) 90).build();
    }
}
