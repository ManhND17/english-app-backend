package com.example.english_app.service.adaptive.event;

import com.example.english_app.dto.request.adaptive.LearningEventRequest;
import com.example.english_app.entity.course.AssignmentSubmission;
import com.example.english_app.entity.enums.DurationSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.stream.Stream;

/**
 * Builds the learning events of the practice modules (design §3.2) and writes them through the outbox, inside
 * the caller's business transaction. Each source reference is stable for one business action, so a retried
 * request or a replayed job never creates a second event.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LearningActivityEvents {

    private static final short SCHEMA_VERSION = 1;

    private final LearningEventOutboxService outbox;
    private final ObjectMapper objectMapper;

    /** One SRS review; duration is left empty so the study-time consumer uses the configured estimate. */
    public void vocabularyReviewed(Long studentId, String attemptId, Long vocabularyId, Short topicId,
                                   ReviewRating rating) {
        ObjectNode payload = objectMapper.createObjectNode()
                .put("rating", rating.name())
                .put("vocabularyId", vocabularyId);
        if (topicId != null) payload.put("topicId", topicId);
        outbox.saveOutbox(LearningEventRequest.builder()
                .studentId(studentId)
                .eventType(LearningEventType.VOCAB_REVIEWED)
                .source(LearningEventSource.VOCAB_REVIEW)
                .sourceReference(attemptId)
                .skill(LearnerSkill.VOCABULARY)
                .entityType("VOCABULARY")
                .entityId(vocabularyId)
                .score(ratingScore(rating))
                .payload(payload)
                .schemaVersion(SCHEMA_VERSION)
                .build());
    }

    /** First transition of a mini-game round to COMPLETED; duration is the time spent answering, measured on the server. */
    public void minigameRoundCompleted(MinigameRound round) {
        Long topicId = round.getVocabulary().getTopic().getId().longValue();
        ObjectNode payload = objectMapper.createObjectNode()
                .put("roundId", round.getId())
                .put("topicId", topicId)
                .put("vocabularyId", round.getVocabulary() == null ? null : round.getVocabulary().getId())
                .put("totalQuestions", round.getTotalQuestions())
                .put("correctCount", round.getCorrectCount());
        outbox.saveOutbox(LearningEventRequest.builder()
                .studentId(round.getStudent().getId())
                .eventType(LearningEventType.VOCAB_ROUND_COMPLETED)
                .source(LearningEventSource.MINIGAME_ROUND)
                .sourceReference(String.valueOf(round.getId()))
                .skill(LearnerSkill.VOCABULARY)
                .entityType("TOPIC")
                .entityId(topicId)
                .score(round.getScore())
                // Sum of the time spent on each question (capped per question), not start-to-completion: a round
                // opened in the morning and finished at night took minutes, not hours.
                .durationSeconds(round.getDurationSeconds())
                .durationSource(DurationSource.MEASURED)
                .payload(payload)
                .schemaVersion(SCHEMA_VERSION)
                .occurredAt(round.getCompletedAt())
                .build());
    }

    /** One assessed example word. Without a score the learner model has nothing to learn, so no event. */
    public void pronunciationPracticed(Long studentId, Long logId, Long exampleWordId, Short phonemeId,
                                       Short overallScore) {
        if (overallScore == null) {
            log.warn("Pronunciation log {} has no overall score; no learning event", logId);
            return;
        }
        ObjectNode payload = objectMapper.createObjectNode().put("exampleWordId", exampleWordId);
        if (phonemeId != null) payload.put("phonemeId", phonemeId);
        outbox.saveOutbox(LearningEventRequest.builder()
                .studentId(studentId)
                .eventType(LearningEventType.PRONUNCIATION_PRACTICED)
                .source(LearningEventSource.PRONUNCIATION_LOG)
                .sourceReference(String.valueOf(logId))
                .skill(LearnerSkill.PRONUNCIATION)
                .entityType("EXAMPLE_WORD")
                .entityId(exampleWordId)
                .score(clampScore(overallScore))
                .payload(payload)
                .schemaVersion(SCHEMA_VERSION)
                .build());
    }

    /** Speaking session whose report has just become COMPLETED; score = mean of the available scores. */
    public void speakingSessionEvaluated(SpeakingSession session) {
        Short score = averageScore(session.getTaskCompletionScore(), session.getFluencyScore(),
                session.getIntonationScore());
        if (score == null) {
            log.warn("Speaking session {} has no score; no learning event", session.getId());
            return;
        }
        LocalDateTime endedAt = session.getEndedAt() == null ? LocalDateTime.now() : session.getEndedAt();
        Long scenarioId = session.getScenario().getId().longValue();
        ObjectNode payload = objectMapper.createObjectNode()
                .put("sessionId", session.getId())
                .put("scenarioId", scenarioId)
                .put("hintUsedCount", session.getHintUsedCount() == null ? 0 : session.getHintUsedCount());
        putIfPresent(payload, "taskCompletionScore", session.getTaskCompletionScore());
        putIfPresent(payload, "fluencyScore", session.getFluencyScore());
        putIfPresent(payload, "intonationScore", session.getIntonationScore());
        outbox.saveOutbox(LearningEventRequest.builder()
                .studentId(session.getStudent().getId())
                .eventType(LearningEventType.SPEAKING_SESSION_EVALUATED)
                .source(LearningEventSource.SPEAKING_SESSION)
                .sourceReference(String.valueOf(session.getId()))
                .skill(LearnerSkill.SPEAKING)
                .entityType("SCENARIO")
                .entityId(scenarioId)
                .score(score)
                .durationSeconds(measuredSeconds(session.getStartedAt(), endedAt))
                .durationSource(DurationSource.MEASURED)
                .payload(payload)
                .schemaVersion(SCHEMA_VERSION)
                .occurredAt(endedAt)
                .build());
    }

    /**
     * A submitted reading, listening or grammar attempt. Everything the learner model weighs it by (repeat within
     * the window, listens over the limit) is decided at submit time and carried in the payload, so replaying the
     * event gives the same result even after the settings change.
     */
    public void skillExerciseCompleted(SkillExerciseAttempt attempt, int maxListens) {
        SkillExercise exercise = attempt.getExercise();
        ObjectNode payload = objectMapper.createObjectNode()
                .put("exerciseId", exercise.getId())
                .put("exerciseVersion", exercise.getVersion())
                .put("title", exercise.getTitle())
                .put("skill", exercise.getSkill().name())
                .put("cefr", exercise.getCefrLevel().name())
                .put("correctCount", attempt.getCorrectCount())
                .put("totalCount", attempt.getTotalCount())
                .put("attemptNo", attempt.getAttemptNo())
                .put("repeatWithin24h", Boolean.TRUE.equals(attempt.getRepeatWithin24h()));
        if (exercise.getTopic() != null) payload.put("topicId", exercise.getTopic().getId());
        if (exercise.getGrammarPoint() != null) payload.put("grammarPointId", exercise.getGrammarPoint().getId());
        if (exercise.getSkill() == PracticeSkill.LISTENING) {
            payload.put("listenCount", attempt.getListenCount()).put("maxListens", maxListens);
        }
        outbox.saveOutbox(LearningEventRequest.builder()
                .studentId(attempt.getStudent().getId())
                .eventType(LearningEventType.SKILL_EXERCISE_COMPLETED)
                .source(LearningEventSource.SKILL_EXERCISE_ATTEMPT)
                .sourceReference(String.valueOf(attempt.getId()))
                .skill(LearnerSkill.valueOf(exercise.getSkill().name()))
                .entityType("SKILL_EXERCISE")
                .entityId(exercise.getId())
                .score(attempt.getScore())
                .durationSeconds(attempt.getDurationSeconds())
                .durationSource(DurationSource.MEASURED)
                .payload(payload)
                .schemaVersion(SCHEMA_VERSION)
                .occurredAt(attempt.getSubmittedAt())
                .build());
    }

    /** Each grading revision is its own event, so a re-grade refreshes the plan again. */
    public void assignmentGraded(AssignmentSubmission submission) {
        var assignment = submission.getAssignment();
        ObjectNode payload = objectMapper.createObjectNode()
                .put("assignmentId", assignment.getId())
                .put("submissionId", submission.getId())
                .put("gradingRevision", submission.getGradingRevision());
        if (assignment.getModuleType() != null) payload.put("moduleType", assignment.getModuleType().name());
        outbox.saveOutbox(LearningEventRequest.builder()
                .studentId(submission.getStudent().getId())
                .eventType(LearningEventType.ASSIGNMENT_GRADED)
                .source(LearningEventSource.ASSIGNMENT_SUBMISSION)
                .sourceReference(submission.getId() + ":" + submission.getGradingRevision())
                .skill(assignment.getModuleType() == null ? null : LearnerSkill.valueOf(assignment.getModuleType().name()))
                .entityType("ASSIGNMENT")
                .entityId(assignment.getId())
                .score(submission.getScore() == null ? null
                        : clampScore(submission.getScore().setScale(0, RoundingMode.HALF_UP).intValue()))
                .payload(payload)
                .schemaVersion(SCHEMA_VERSION)
                .build());
    }

    static short ratingScore(ReviewRating rating) {
        return switch (rating) {
            case AGAIN -> 0;
            case HARD -> 25;
            case FAIR -> 50;
            case GOOD -> 75;
            case EASY -> 100;
        };
    }

    static Short averageScore(Short... scores) {
        return Stream.of(scores)
                .filter(java.util.Objects::nonNull)
                .mapToInt(Short::intValue)
                .average()
                .stream()
                .mapToObj(value -> clampScore((int) Math.round(value)))
                .findFirst()
                .orElse(null);
    }

    private static Integer measuredSeconds(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || end.isBefore(start)) return null;
        return (int) Math.min(Integer.MAX_VALUE, Duration.between(start, end).toSeconds());
    }

    private static short clampScore(int score) {
        return (short) Math.max(0, Math.min(100, score));
    }

    private static void putIfPresent(ObjectNode payload, String field, Short value) {
        if (value != null) payload.put(field, value);
    }
}
