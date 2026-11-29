package com.example.english_app.service.course;

import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.dto.response.course.SubmissionResultResponse;
import com.example.english_app.entity.course.Assignment;
import com.fasterxml.jackson.databind.JsonNode;
import com.example.english_app.entity.course.AssignmentSubmission;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PracticeType;
import com.example.english_app.entity.enums.ScenarioReviewStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.practice.SkillExerciseService;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.example.english_app.mapper.SpeakingMapper;
import com.example.english_app.repository.speaking.SpeakingTurnRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentReferenceService {
    private final IpaExampleWordRepository wordRepository;
    private final TopicRepository topicRepository;
    private final SpeakingScenarioRepository scenarioRepository;
    private final PronunciationPracticeLogRepository practiceRepository;
    /** VOCABULARY results are whole mini-game rounds, not single answers. */
    private final MinigameRoundRepository roundRepository;
    private final SpeakingSessionRepository sessionRepository;
    private final SkillExerciseRepository exerciseRepository;
    private final SkillExerciseAttemptRepository attemptRepository;
    private final SkillExerciseService skillExerciseService;
    private final AssignmentSubmissionRepository submissionRepository;
    private final SpeakingMapper speakingMapper;
    private final SpeakingTurnRepository speakingTurnRepository;
    private final ObjectMapper objectMapper;

    /** Practice logs whose refId points to an IPA example word; IPA practice currently writes IPA_PHONEME. */
    private static final Set<PracticeType> WORD_PRACTICE_TYPES = EnumSet.of(PracticeType.WORD, PracticeType.IPA_PHONEME);

    public void validateTarget(ModuleType moduleType, Long refId) {
        if (moduleType == null || refId == null || refId <= 0) throw ErrorCode.INVALID_REQUEST.toException();
        boolean exists = switch (moduleType) {
            case PRONUNCIATION -> wordRepository.existsById(refId);
            case VOCABULARY -> refId <= Short.MAX_VALUE && topicRepository.existsById(refId.shortValue());
            // Learner-created scenarios are private, and teacher scenarios awaiting review are not published yet.
            case SPEAKING -> refId <= Integer.MAX_VALUE && scenarioRepository.existsByIdAndOwnerIdIsNullAndReviewStatus(
                    refId.intValue(), ScenarioReviewStatus.APPROVED);
            // The version picked now stays the one assigned, even after the admin publishes a newer one.
            case READING, LISTENING, GRAMMAR -> exerciseRepository.findById(refId)
                    .filter(exercise -> exercise.getStatus() == ExerciseStatus.PUBLISHED
                            && exercise.getSkill().name().equals(moduleType.name()))
                    .isPresent();
        };
        if (!exists) throw ErrorCode.INVALID_REQUEST.toException();
    }

    /**
     * The result must be the student's own, of the assigned content, done after it was assigned (not an earlier
     * practice), and not already handed in for another assignment.
     */
    public void validateResult(Assignment assignment, Long studentId, Long resultId) {
        if (resultId == null || resultId <= 0) throw ErrorCode.INVALID_REQUEST.toException();
        if (submissionRepository.existsByStudentIdAndResultRefIdAndAssignmentModuleTypeAndAssignmentIdNot(
                studentId, resultId, assignment.getModuleType(), assignment.getId())) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        boolean matches = switch (assignment.getModuleType()) {
            case PRONUNCIATION -> practiceRepository.findById(resultId)
                    .filter(result -> result.getStudent().getId().equals(studentId)
                            && WORD_PRACTICE_TYPES.contains(result.getPracticeType())
                            && result.getRefId().equals(assignment.getRefId())
                            && doneAfterAssigned(result.getPracticedAt(), assignment)).isPresent();
            // Vocabulary assignments are submitted as a whole word list (VocabularyAssignmentService), never by one result.
            case VOCABULARY -> false;
            case SPEAKING -> sessionRepository.findById(resultId)
                    .filter(result -> result.getStudent().getId().equals(studentId)
                            && result.getScenario().getId().longValue() == assignment.getRefId()
                            && "COMPLETED".equals(result.getStatus())
                            && doneAfterAssigned(result.getStartedAt(), assignment)).isPresent();
            case READING, LISTENING, GRAMMAR -> attemptRepository.findById(resultId)
                    .filter(result -> result.getStudent().getId().equals(studentId)
                            && result.getStatus() == ExerciseAttemptStatus.SUBMITTED
                            && result.getExercise().getId().equals(assignment.getRefId())
                            && result.getSubmittedAt().isAfter(assignedAt(assignment))).isPresent();
        };
        if (!matches) throw ErrorCode.INVALID_REQUEST.toException();
        if (EnumSet.of(ModuleType.READING, ModuleType.LISTENING, ModuleType.GRAMMAR).contains(assignment.getModuleType())) {
            requireFirstAttemptSinceAssigned(assignment, studentId, resultId);
        }
    }

    /**
     * A submitted attempt shows the answers, explanations and transcript, so a later attempt of the same exercise could
     * just copy them. Only the first attempt submitted after the content was assigned is accepted.
     */
    private void requireFirstAttemptSinceAssigned(Assignment assignment, Long studentId, Long resultId) {
        Long firstId = attemptRepository
                .findFirstByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfterOrderBySubmittedAtAscIdAsc(
                        assignment.getRefId(), studentId, ExerciseAttemptStatus.SUBMITTED, assignedAt(assignment))
                .map(first -> first.getId())
                .orElse(null);
        if (!resultId.equals(firstId)) {
            throw ErrorCode.ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT.toException();
        }
    }

    /**
     * The learning result behind a submission for review: the frozen word list of a vocabulary submission, otherwise
     * the submitted result (empty if it was removed).
     */
    public Optional<SubmissionResultResponse> describeResult(AssignmentSubmission submission) {
        ModuleType moduleType = submission.getAssignment().getModuleType();
        JsonNode snapshot = submission.getResultSnapshot();
        if (snapshot != null) {
            return Optional.of(SubmissionResultResponse.builder()
                    .moduleType(moduleType)
                    .completedAt(submission.getSubmittedAt())
                    .overallScore((int) Math.round(snapshot.path("averageScore").asDouble()))
                    .durationSeconds(snapshot.path("totalDurationSeconds").asInt())
                    .vocabularySnapshot(snapshot)
                    .build());
        }
        return describeResult(moduleType, submission.getResultRefId());
    }

    private Optional<SubmissionResultResponse> describeResult(ModuleType moduleType, Long resultId) {
        if (moduleType == null || resultId == null) {
            return Optional.empty();
        }
        return switch (moduleType) {
            case PRONUNCIATION -> practiceRepository.findById(resultId).map(log -> SubmissionResultResponse.builder()
                    .moduleType(moduleType)
                    .resultId(log.getId())
                    .completedAt(log.getPracticedAt())
                    .overallScore(toInteger(log.getOverallScore()))
                    .fluencyScore(toInteger(log.getFluencyScore()))
                    .completenessScore(toInteger(log.getCompletenessScore()))
                    .stressCorrect(log.getStressCorrect())
                    .studentAudioUrl(log.getAudioUrl())
                    .pronunciationDetail(parseJsonNode(log.getPhonemeDetailJson()))
                    .build());
            case VOCABULARY -> roundRepository.findById(resultId).map(round -> SubmissionResultResponse.builder()
                    .moduleType(moduleType)
                    .resultId(round.getId())
                    .completedAt(round.getCompletedAt())
                    .overallScore(toInteger(round.getScore()))
                    .correctCount(round.getCorrectCount())
                    .totalQuestions(round.getTotalQuestions())
                    .durationSeconds(round.getDurationSeconds())
                    .xpEarned(round.getXpEarned())
                    .build());
            case SPEAKING -> sessionRepository.findById(resultId).map(session -> {
                List<SpeakingTurn> turns = speakingTurnRepository.findBySessionIdOrderByTurnIndexAscIdAsc(session.getId());
                return SubmissionResultResponse.builder()
                        .moduleType(moduleType)
                        .resultId(session.getId())
                        .completedAt(session.getEndedAt())
                        .taskCompletionScore(toInteger(session.getTaskCompletionScore()))
                        .fluencyScore(toInteger(session.getFluencyScore()))
                        .intonationScore(toInteger(session.getIntonationScore()))
                        .xpEarned(toInteger(session.getXpEarned()))
                        .speakingSessionResult(speakingMapper.toSessionResponse(session, turns))
                        .build();
            });
            case READING, LISTENING, GRAMMAR -> skillExerciseService.submittedResult(resultId)
                    .map(result -> SubmissionResultResponse.builder()
                            .moduleType(moduleType)
                            .resultId(result.getAttemptId())
                            .completedAt(result.getSubmittedAt())
                            .overallScore(toInteger(result.getScore()))
                            .correctCount(toInteger(result.getCorrectCount()))
                            .totalQuestions(toInteger(result.getTotalCount()))
                            .durationSeconds(result.getDurationSeconds())
                            .skillExerciseResult(result)
                            .build());
        };
    }

    private static boolean doneAfterAssigned(LocalDateTime doneAt, Assignment assignment) {
        LocalDateTime assignedAt = assignedAt(assignment);
        return doneAt != null && (assignedAt == null || doneAt.isAfter(assignedAt));
    }

    /** When the content was assigned: the latest content change, else creation. */
    private static LocalDateTime assignedAt(Assignment assignment) {
        return assignment.getContentUpdatedAt() != null ? assignment.getContentUpdatedAt() : assignment.getCreatedAt();
    }

    private static Integer toInteger(Short value) {
        return value != null ? value.intValue() : null;
    }

    private JsonNode parseJsonNode(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }
}
