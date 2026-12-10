package com.example.english_app.service.speaking;

import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.entity.speaking.*;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.gamification.XpLedgerService;
import com.example.english_app.service.systemsetting.DefaultSystemSettings;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.SpeakingXpConfig;
import com.example.english_app.repository.speaking.*;
import com.example.english_app.repository.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.service.course.CourseContentAccess;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;

class SpeakingStoreTest {
    final SpeakingSessionRepository sessions = mock(SpeakingSessionRepository.class);
    final SpeakingScenarioRepository scenarios = mock(SpeakingScenarioRepository.class);
    final SpeakingStartRequestRepository startRequests = mock(SpeakingStartRequestRepository.class);
    final SpeakingTurnRepository turns = mock(SpeakingTurnRepository.class);
    final SpeakingJobRepository jobs = mock(SpeakingJobRepository.class);
    final StudentStatRepository stats = mock(StudentStatRepository.class);
    final XpLedgerService xpLedger = mock(XpLedgerService.class);
    final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    final LearningActivityEvents learningActivityEvents = mock(LearningActivityEvents.class);
    final SystemSettingService settings = DefaultSystemSettings.defaults();
    final SpeakingStore store = new SpeakingStore(sessions, scenarios, startRequests, turns, mock(UserRepository.class), jobs, stats, xpLedger,
            new SpeakingJson(new ObjectMapper()), publisher, learningActivityEvents,
            new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)),
            settings);
    SpeakingSession session;

    @BeforeEach void setup() {
        session = SpeakingSession.builder().id(1L).student(User.builder().id(7L).build()).build();
        when(sessions.lockById(1L)).thenReturn(Optional.of(session));
        when(sessions.findById(1L)).thenReturn(Optional.of(session));
        when(startRequests.claim(anyLong(), anyString(), anyInt())).thenReturn(1);
    }

    @Test void retryWakesTheWorkerInsteadOfWaitingForTheScheduledPoll() {
        session.setStatus("ONGOING");
        when(turns.findBySessionIdOrderByTurnIndexAscIdAsc(1L)).thenReturn(List.of());

        store.retry(1L, 7L, null);

        verify(jobs).resetFailed(1L, null, SpeakingStore.MAX_JOB_ATTEMPTS);
        verify(publisher).publishEvent(any(SpeakingJobCreatedEvent.class));
    }

    @Test void reportOwnershipDoesNotTakeWriteLock() {
        assertThat(store.owned(1L, 7L)).isSameAs(session);
        verify(sessions, never()).lockById(anyLong());
    }

    @Test void otherStudentCannotReadOrMutate() {
        assertThatThrownBy(() -> store.owned(1L, 8L)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> store.end(1L, 8L)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> store.submit(1L, 8L, "request01", "hash", null, null, "Hi"))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(jobs, turns);
    }

    @Test void inactiveScenarioCannotStart() {
        when(scenarios.findById(1)).thenReturn(Optional.of(SpeakingScenario.builder().isActive(false).build()));
        assertThatThrownBy(() -> store.start(7L, 1, "startkey1", 10)).isInstanceOf(RuntimeException.class);
        verify(sessions, never()).saveAndFlush(any());
        verifyNoInteractions(jobs);
    }

    @Test void anotherLearnersScenarioCannotStart() {
        when(scenarios.findById(1)).thenReturn(Optional.of(
                SpeakingScenario.builder().id(1).isActive(true).ownerId(8L).build()));
        assertThatThrownBy(() -> store.start(7L, 1, "startkey1", 10))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_NOT_FOUND);
        verify(sessions, never()).saveAndFlush(any());
    }

    @Test void deletedOwnScenarioCannotStart() {
        when(scenarios.findById(1)).thenReturn(Optional.of(SpeakingScenario.builder().id(1).isActive(true)
                .ownerId(7L).deletedAt(LocalDateTime.now()).build()));
        assertThatThrownBy(() -> store.start(7L, 1, "startkey1", 10))
                .extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_NOT_FOUND);
    }

    @Test void ownScenarioSnapshotCarriesTheTurnLimit() {
        when(scenarios.findById(1)).thenReturn(Optional.of(SpeakingScenario.builder().id(1).isActive(true)
                .ownerId(7L).aiSystemPrompt("").contextDescription("A cafe").aiRoleName("Barista")
                .goalDescription("Order a drink").cefrLevel(CefrLevel.A2)
                .hintPhrasesJson("[]").build()));
        when(sessions.saveAndFlush(any())).thenAnswer(call -> {
            SpeakingSession s = call.getArgument(0);
            s.setId(2L);
            return s;
        });
        when(turns.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        SpeakingSession started = store.start(7L, 1, "startkey1", 12);

        assertThat(store.studentTurnLimit(started)).isEqualTo(12);
        assertThat(started.getScenarioSnapshotJson()).contains("\"custom\":true");
    }

    @Test void customScenarioSessionStopsAtTheTurnLimit() {
        session.setStatus("ONGOING");
        session.setScenarioSnapshotJson("{\"custom\":true,\"studentTurnLimit\":2}");
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(
                summary(SpeakerRole.AI, "COMPLETED"),
                summary(SpeakerRole.STUDENT, "COMPLETED"),
                summary(SpeakerRole.AI, "COMPLETED"),
                summary(SpeakerRole.STUDENT, "COMPLETED"),
                summary(SpeakerRole.AI, "COMPLETED")));

        assertThatThrownBy(() -> store.submit(1L, 7L, "request01", "hash", null, null, "Hi"))
                .extracting("errorCode").isEqualTo(ErrorCode.SPEAKING_TURN_LIMIT_REACHED);
        verify(turns, never()).saveAndFlush(any());
    }

    @Test void scenarioWithoutHintsReturnsNoneAndCountsNothing() {
        session.setStatus("ONGOING");
        session.setScenarioSnapshotJson("{\"hints\":[]}");
        session.setHintRequestsJson("[]");

        assertThat(store.hint(1L, 7L, "hintkey01")).isEmpty();
        assertThat(session.getHintUsedCount()).isNotEqualTo((short) 1);
    }

    @Test void customScenarioEarnsTheFlatReward() {
        var job = new SpeakingStore.Job(11L, 1L, null, "SESSION_EVALUATION", 1, "lease-token");
        session.setStatus("EVALUATING");
        session.setScenarioSnapshotJson("{\"custom\":true,\"studentTurnLimit\":10}");
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));

        store.reportDone(job, new ObjectMapper().createObjectNode().put("task_completion_score", 100), null, null);

        assertThat(session.getXpEarned()).isEqualTo(SpeakingXpConfig.DEFAULT.xpFor(true, 0));
        verify(xpLedger).award(7L, SpeakingXpConfig.DEFAULT.xpFor(true, 0));
    }

    @Test void endClosesInputWhileAcceptedTurnFinishesAndIsIdempotent() {
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(summary(SpeakerRole.STUDENT, "PENDING")));
        store.end(1L, 7L);
        assertThat(session.getStatus()).isEqualTo("EVALUATING");
        store.end(1L, 7L);
        verify(jobs, times(1)).enqueue(1L, null, "SESSION_EVALUATION");
        assertThatThrownBy(() -> store.submit(1L, 7L, "request01", "hash", null, null, "Hi"))
                .isInstanceOf(RuntimeException.class);
    }

    @Test void completedEndNeverEnqueuesOrAwardsAgain() {
        session.setStatus("COMPLETED");
        assertThat(store.end(1L, 7L)).isSameAs(session);
        verifyNoInteractions(jobs, turns);
    }

    @Test void endWithoutStudentTurnCompletesWithoutCreatingReportJobOrReward() {
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(summary(SpeakerRole.AI, "COMPLETED")));

        assertThat(store.end(1L, 7L).getStatus()).isEqualTo("CANCELLED");
        assertThat(session.getEndedAt()).isNotNull();
        assertThat(session.getEvaluationJson()).isNull();
        verifyNoInteractions(jobs);
    }

    @Test void duplicateKeyReturnsExistingEvenAfterEndButChangedPayloadConflicts() {
        session.setStatus("EVALUATING");
        var existing = SpeakingTurn.builder().id(3L).inputHash("same").build();
        when(turns.findBySessionIdAndRequestKey(1L, "request01")).thenReturn(Optional.of(existing));
        assertThat(store.submit(1L, 7L, "request01", "same", null, null, "Hi")).isSameAs(existing);
        assertThatThrownBy(() -> store.submit(1L, 7L, "request01", "different", null, null, "Bye"))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(jobs);
        verify(turns, never()).saveAndFlush(any());
    }

    @Test void pendingTurnPreventsHistoryOverwrite() {
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(summary(SpeakerRole.STUDENT, "PENDING")));
        assertThatThrownBy(() -> store.submit(1L, 7L, "request01", "hash", null, null, "Hi"))
                .isInstanceOf(RuntimeException.class);
        verify(turns, never()).saveAndFlush(any());
    }

    @Test void silentRecordingIsSkippedSoTheLearnerCanSpeakAgain() {
        var job = new SpeakingStore.Job(11L, 1L, 3L, "INPUT", 1, "lease-token");
        var turn = SpeakingTurn.builder().id(3L).speaker(SpeakerRole.STUDENT).status("PENDING").build();
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));
        when(jobs.maxAttempts(11L)).thenReturn(3);
        when(turns.findById(3L)).thenReturn(Optional.of(turn));

        store.failed(job, ErrorCode.SPEAKING_AUDIO_NO_SPEECH.toException());

        assertThat(turn.getStatus()).isEqualTo(SpeakingStore.SKIPPED);
        assertThat(turn.getErrorCode()).isEqualTo("SPEAKING_AUDIO_NO_SPEECH");
        assertThat(turn.getEvaluationStatus()).isEqualTo("NOT_APPLICABLE");
        // The job is closed, not FAILED, so a session retry never transcribes the same silence again.
        verify(jobs).complete(11L);
        verify(jobs, never()).updateFailure(anyLong(), anyString(), anyInt());
    }

    @Test void lateUploadOnlyWritesTheAudioLinkSoTheTranscriptStays() {
        store.attachAudioUrl(1L, 7L, 3L, "https://cdn.test/student.wav");

        verify(turns).attachAudioUrl(1L, 3L, "https://cdn.test/student.wav");
        verify(turns, never()).findById(anyLong());
        verify(turns, never()).save(any());
    }

    @Test void corruptInputIsTerminalWithoutRetryOrEvaluationAndSessionCanEnd() {
        var job = new SpeakingStore.Job(11L, 1L, 3L, "INPUT", 1, "lease-token");
        var turn = SpeakingTurn.builder().id(3L).speaker(SpeakerRole.STUDENT).status("PENDING").build();
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));
        when(turns.findById(3L)).thenReturn(Optional.of(turn));

        store.failed(job, ErrorCode.AUDIO_EMPTY_OR_CORRUPT.toException());

        assertThat(turn.getStatus()).isEqualTo(SpeakingStore.SKIPPED);
        assertThat(turn.getErrorCode()).isEqualTo("AUDIO_EMPTY_OR_CORRUPT");
        assertThat(turn.getAudioAnalysisStatus()).isEqualTo("UNSUPPORTED_OR_CORRUPT_AUDIO");
        assertThat(turn.getEvaluationStatus()).isEqualTo("NOT_APPLICABLE");
        verify(jobs).complete(11L);
        verify(jobs, never()).updateFailure(anyLong(), anyString(), anyInt());
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(
                summary(SpeakerRole.AI, "COMPLETED"), summary(SpeakerRole.STUDENT, SpeakingStore.SKIPPED)));
        assertThat(store.end(1L, 7L).getStatus()).isEqualTo("CANCELLED");
        verify(jobs, never()).enqueue(anyLong(), any(), anyString());
    }

    @Test void turnAcceptedBeforeEndIsGradedWithoutAReply() {
        session.setStatus("EVALUATING");
        var job = new SpeakingStore.Job(12L, 1L, 3L, "INPUT", 1, "lease-token");
        var turn = SpeakingTurn.builder().id(3L).turnIndex(4).speaker(SpeakerRole.STUDENT).status("PENDING").build();
        when(jobs.findCurrentForUpdate(12L, "lease-token")).thenReturn(Optional.of(12L));
        when(turns.findById(3L)).thenReturn(Optional.of(turn));

        store.inputDone(job, "See you", "{\"wordCount\":2}");

        assertThat(turn.getStatus()).isEqualTo("COMPLETED");
        verify(jobs).enqueue(1L, 3L, "TURN_EVALUATION");
        verify(jobs, never()).enqueue(anyLong(), anyLong(), eq("RESPONSE"));
        verify(turns, never()).saveAndFlush(any());
    }

    @Test void skippedTurnDoesNotBlockTheNextTurnNorCountTowardsTheLimit() {
        session.setStatus("ONGOING");
        session.setScenarioSnapshotJson("{\"custom\":true,\"studentTurnLimit\":1}");
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(
                summary(SpeakerRole.AI, "COMPLETED"),
                summary(SpeakerRole.STUDENT, SpeakingStore.SKIPPED)));
        when(turns.saveAndFlush(any())).thenAnswer(call -> {
            SpeakingTurn t = call.getArgument(0);
            t.setId(9L);
            return t;
        });

        SpeakingTurn next = store.submit(1L, 7L, "request02", "hash", null, null, "Hello again");

        assertThat(next.getSpeaker()).isEqualTo(SpeakerRole.STUDENT);
        verify(jobs).enqueue(1L, 9L, "INPUT");
    }

    @Test void endWithOnlySkippedTurnsCancelsInsteadOfEvaluating() {
        session.setStatus("ONGOING");
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(
                summary(SpeakerRole.AI, "COMPLETED"),
                summary(SpeakerRole.STUDENT, SpeakingStore.SKIPPED)));

        assertThat(store.end(1L, 7L).getStatus()).isEqualTo("CANCELLED");
        verify(jobs, never()).enqueue(anyLong(), any(), anyString());
    }

    @Test void retryStopsOnceTheJobUsedItsWholeBudget() {
        session.setStatus("EVALUATION_FAILED");
        when(jobs.resetFailed(1L, null, SpeakingStore.MAX_JOB_ATTEMPTS)).thenReturn(0);
        when(jobs.countFailed(1L, null)).thenReturn(1L);

        assertThatThrownBy(() -> store.retry(1L, 7L, null))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SPEAKING_RETRY_LIMIT_REACHED);
        verify(publisher, never()).publishEvent(any());
    }

    @Test void aRepeatedReportOfACompletedSessionAddsNoXp() {
        var job = new SpeakingStore.Job(11L, 1L, null, "SESSION_EVALUATION", 1, "lease-token");
        session.setStatus("COMPLETED");
        session.setTaskCompletionScore((short) 80);
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));
        store.reportDone(job, new ObjectMapper().createObjectNode().put("task_completion_score", 100), null, null);
        assertThat(session.getTaskCompletionScore()).isEqualTo((short) 80);
        verify(xpLedger, never()).award(anyLong(), anyInt());
        verify(stats, never()).recordActivityDay(anyLong(), any());
        verify(jobs).complete(11L);
    }

    @Test void completingReportAwardsTheXpConfiguredByAdmins() {
        var job = new SpeakingStore.Job(11L, 1L, null, "SESSION_EVALUATION", 1, "lease-token");
        session.setStatus("EVALUATING");
        when(settings.get(SpeakingXpConfig.class)).thenReturn(new SpeakingXpConfig(40, 0, 0, 7));
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));

        store.reportDone(job, new ObjectMapper().createObjectNode().put("task_completion_score", 90), null, null);

        assertThat(session.getXpEarned()).isEqualTo((short) 40);
        verify(xpLedger).award(7L, 40);
    }

    @Test void aRepeatedReportKeepsTheXpAwardedBeforeTheAmountsChanged() {
        var job = new SpeakingStore.Job(11L, 1L, null, "SESSION_EVALUATION", 1, "lease-token");
        session.setStatus("COMPLETED");
        session.setXpEarned((short) 30);
        when(settings.get(SpeakingXpConfig.class)).thenReturn(new SpeakingXpConfig(40, 0, 0, 7));
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));

        store.reportDone(job, new ObjectMapper().createObjectNode().put("task_completion_score", 90), null, null);

        assertThat(session.getXpEarned()).isEqualTo((short) 30);
        verify(xpLedger, never()).award(anyLong(), anyInt());
    }

    @Test void completingReportCountsTheDayForTheStreak() {
        var job = new SpeakingStore.Job(11L, 1L, null, "SESSION_EVALUATION", 1, "lease-token");
        session.setStatus("EVALUATING");
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));
        store.reportDone(job, new ObjectMapper().createObjectNode().put("task_completion_score", 80), null, null);
        verify(xpLedger).award(7L, 30);
        verify(stats).recordActivityDay(7L, LocalDate.now(AppTimeZone.ZONE));
        verify(learningActivityEvents).speakingSessionEvaluated(session);
    }

    @Test void alreadyCompletedReportDoesNotEmitASecondLearningEvent() {
        var job = new SpeakingStore.Job(11L, 1L, null, "SESSION_EVALUATION", 1, "lease-token");
        session.setStatus("COMPLETED");
        when(jobs.findCurrentForUpdate(11L, "lease-token")).thenReturn(Optional.of(11L));
        store.reportDone(job, new ObjectMapper().createObjectNode().put("task_completion_score", 80), null, null);
        verify(learningActivityEvents, never()).speakingSessionEvaluated(any());
        verify(jobs).complete(11L);
    }

    @Test void endSkipsTheReplyNoWorkerHasStarted() {
        var reply = summary(SpeakerRole.AI, "PENDING");
        var replyTurn = SpeakingTurn.builder().id(reply.id()).speaker(SpeakerRole.AI).status("PENDING").build();
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(summary(SpeakerRole.STUDENT, "COMPLETED"), reply));
        when(jobs.cancelPending(reply.id(), "RESPONSE")).thenReturn(1);
        when(turns.findById(reply.id())).thenReturn(Optional.of(replyTurn));

        store.end(1L, 7L);

        assertThat(replyTurn.getStatus()).isEqualTo(SpeakingStore.SKIPPED);
        assertThat(session.getStatus()).isEqualTo("EVALUATING");
        verify(jobs).enqueue(1L, null, "SESSION_EVALUATION");
    }

    @Test void endLeavesAReplyAlreadyRunningToFinish() {
        var reply = summary(SpeakerRole.AI, "PENDING");
        when(turns.findSummariesBySessionId(1L)).thenReturn(List.of(summary(SpeakerRole.STUDENT, "COMPLETED"), reply));
        when(jobs.cancelPending(reply.id(), "RESPONSE")).thenReturn(0);

        store.end(1L, 7L);

        verify(turns, never()).findById(reply.id());
        assertThat(session.getStatus()).isEqualTo("EVALUATING");
    }

    private static int nextId = 100;

    private static SpeakingTurnSummary summary(SpeakerRole speaker, String status) {
        int id = nextId++;
        return new SpeakingTurnSummary((long) id, id, speaker, status,
                speaker == SpeakerRole.STUDENT ? "PENDING" : "NOT_APPLICABLE", null, null, null, null, null, "",
                null, null, null, null, false, null, false);
    }
}
