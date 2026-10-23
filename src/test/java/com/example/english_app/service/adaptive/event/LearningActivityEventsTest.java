package com.example.english_app.service.adaptive.event;

import com.example.english_app.dto.request.adaptive.LearningEventRequest;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.DurationSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class LearningActivityEventsTest {

    private final LearningEventOutboxService outbox = mock(LearningEventOutboxService.class);
    private final LearningActivityEvents events = new LearningActivityEvents(outbox, new ObjectMapper());

    @Test
    void vocabularyReviewCarriesTheRatingTheLearnerModelReads() {
        events.vocabularyReviewed(7L, "3f1c2a8e-1b2c-4d5e-8f90-1234567890ab", 55L, (short) 4, ReviewRating.GOOD);

        LearningEventRequest request = captured();
        assertThat(request.getEventType()).isEqualTo(LearningEventType.VOCAB_REVIEWED);
        assertThat(request.getSource()).isEqualTo(LearningEventSource.VOCAB_REVIEW);
        assertThat(request.getSourceReference()).isEqualTo("3f1c2a8e-1b2c-4d5e-8f90-1234567890ab");
        assertThat(request.getPayload().path("rating").asText()).isEqualTo("GOOD");
        assertThat(request.getScore()).isEqualTo((short) 75);
        assertThat(request.getEntityId()).isEqualTo(55L);
        assertThat(request.getDurationSeconds()).isNull(); // study time uses the configured estimate
    }

    @Test
    void minigameRoundIsMeasuredOnTheServerAndKeyedByRound() {
        LocalDateTime started = LocalDateTime.of(2026, 10, 9, 9, 0);
        MinigameRound round = MinigameRound.builder()
                .id(11L).student(User.builder().id(7L).build()).topic(Topic.builder().id((short) 5).build())
                .vocabulary(Vocabulary.builder().id(41L).build()).totalQuestions(4).correctCount(3).score((short) 75)
                .durationSeconds(95)
                // opened in the morning, finished at night: only the time spent answering counts
                .startedAt(started).completedAt(started.plusHours(10)).build();

        events.minigameRoundCompleted(round);

        LearningEventRequest request = captured();
        assertThat(request.getSourceReference()).isEqualTo("11");
        assertThat(request.getScore()).isEqualTo((short) 75);
        assertThat(request.getPayload().path("totalQuestions").asInt()).isEqualTo(4);
        assertThat(request.getPayload().path("vocabularyId").asLong()).isEqualTo(41L);
        assertThat(request.getPayload().has("gameType")).isFalse();
        assertThat(request.getDurationSeconds()).isEqualTo(95);
        assertThat(request.getDurationSource()).isEqualTo(DurationSource.MEASURED);
        assertThat(request.getOccurredAt()).isEqualTo(started.plusHours(10));
        assertThat(request.getEntityId()).isEqualTo(5L);
    }

    @Test
    void pronunciationWithoutScoreIsNotRecorded() {
        events.pronunciationPracticed(7L, 90L, 10L, (short) 3, null);

        verify(outbox, never()).saveOutbox(any());
    }

    @Test
    void pronunciationIsKeyedByPracticeLog() {
        events.pronunciationPracticed(7L, 90L, 10L, (short) 3, (short) 85);

        LearningEventRequest request = captured();
        assertThat(request.getSourceReference()).isEqualTo("90");
        assertThat(request.getSkill()).isEqualTo(LearnerSkill.PRONUNCIATION);
        assertThat(request.getScore()).isEqualTo((short) 85);
        assertThat(request.getPayload().path("phonemeId").asInt()).isEqualTo(3);
    }

    @Test
    void speakingScoreIsTheMeanOfAvailableScores() {
        LocalDateTime started = LocalDateTime.of(2026, 10, 9, 9, 0);
        SpeakingSession session = SpeakingSession.builder()
                .id(21L).student(User.builder().id(7L).build())
                .scenario(SpeakingScenario.builder().id(3).build())
                .taskCompletionScore((short) 80).fluencyScore((short) 60)
                .startedAt(started).endedAt(started.plusMinutes(6)).build();

        events.speakingSessionEvaluated(session);

        LearningEventRequest request = captured();
        assertThat(request.getSourceReference()).isEqualTo("21");
        assertThat(request.getScore()).isEqualTo((short) 70);
        assertThat(request.getDurationSeconds()).isEqualTo(360);
        assertThat(request.getEntityId()).isEqualTo(3L);
    }

    @Test
    void skillExerciseCarriesWhatTheLearnerModelWeighsItBy() {
        LocalDateTime submitted = LocalDateTime.of(2026, 10, 21, 9, 7);
        SkillExercise exercise = SkillExercise.builder()
                .id(12L).skill(PracticeSkill.LISTENING).cefrLevel(CefrLevel.A2).title("At the market")
                .version((short) 2).topic(Topic.builder().id((short) 3).build()).build();
        SkillExerciseAttempt attempt = SkillExerciseAttempt.builder()
                .id(501L).exercise(exercise).student(User.builder().id(7L).build()).attemptNo((short) 2)
                .score((short) 67).correctCount((short) 4).totalCount((short) 6).durationSeconds(412)
                .listenCount((short) 3).repeatWithin24h(true).submittedAt(submitted).build();

        events.skillExerciseCompleted(attempt, 2);

        LearningEventRequest request = captured();
        assertThat(request.getEventType()).isEqualTo(LearningEventType.SKILL_EXERCISE_COMPLETED);
        assertThat(request.getSource()).isEqualTo(LearningEventSource.SKILL_EXERCISE_ATTEMPT);
        assertThat(request.getSourceReference()).isEqualTo("501");
        assertThat(request.getSkill()).isEqualTo(LearnerSkill.LISTENING);
        assertThat(request.getScore()).isEqualTo((short) 67);
        assertThat(request.getDurationSeconds()).isEqualTo(412);
        assertThat(request.getDurationSource()).isEqualTo(DurationSource.MEASURED);
        assertThat(request.getOccurredAt()).isEqualTo(submitted);
        assertThat(request.getPayload().path("totalCount").asInt()).isEqualTo(6);
        assertThat(request.getPayload().path("repeatWithin24h").asBoolean()).isTrue();
        assertThat(request.getPayload().path("listenCount").asInt()).isEqualTo(3);
        assertThat(request.getPayload().path("maxListens").asInt()).isEqualTo(2);
        assertThat(request.getPayload().path("topicId").asInt()).isEqualTo(3);
        assertThat(request.getPayload().path("title").asText()).isEqualTo("At the market");
    }

    @Test
    void eachGradingRevisionIsItsOwnEvent() {
        AssignmentSubmission submission = AssignmentSubmission.builder()
                .id(4L).student(User.builder().id(7L).build())
                .assignment(Assignment.builder().id(3L).moduleType(ModuleType.SPEAKING).build())
                .score(new BigDecimal("90.6")).gradingRevision(2L).build();

        events.assignmentGraded(submission);

        LearningEventRequest request = captured();
        assertThat(request.getSourceReference()).isEqualTo("4:2");
        assertThat(request.getSkill()).isEqualTo(LearnerSkill.SPEAKING);
        assertThat(request.getScore()).isEqualTo((short) 91);
    }

    private LearningEventRequest captured() {
        ArgumentCaptor<LearningEventRequest> captor = ArgumentCaptor.forClass(LearningEventRequest.class);
        verify(outbox).saveOutbox(captor.capture());
        return captor.getValue();
    }
}
