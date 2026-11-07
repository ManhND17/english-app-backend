package com.example.english_app.service.speaking;

import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.entity.speaking.*;
import com.example.english_app.service.integration.TtsGenerationService;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.AdditionalMatchers.aryEq;

class SpeakingWorkerTest {
    final SpeakingStore store = mock(SpeakingStore.class);
    final SpeakingAiClient ai = mock(SpeakingAiClient.class);
    final TtsGenerationService tts = mock(TtsGenerationService.class);
    final AzureTtsService azureTts = mock(AzureTtsService.class);
    final CloudinaryService cloudinary = mock(CloudinaryService.class);
    final SpeakingJson json = new SpeakingJson(new ObjectMapper());
    final SpeakingWorker worker = new SpeakingWorker(store, json, ai,
            new SpeakingTranscriber(ai, new com.example.english_app.config.AzureSpeechConfig("", "japaneast", 10, 60), new com.fasterxml.jackson.databind.ObjectMapper()),
            new AudioMetricsService(), tts, azureTts, cloudinary);

    SpeakingStore.Job job(String kind) {
        when(store.session(1L)).thenReturn(SpeakingSession.builder().scenarioSnapshotJson("{\"cefr\":\"A2\"}").build());
        return new SpeakingStore.Job(1, 1, 2L, kind, 1, "token");
    }
    @AfterEach void close() { worker.close(); }

    @Test void ttsRetryReusesDurableTextWithoutLlm() throws Exception {
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().transcriptText("Hello").responseTextReady(true).build());
        when(azureTts.synthesizeSentence("Hello", "en-US-AvaMultilingualNeural")).thenReturn(new byte[]{1});
        worker.process(job);
        verifyNoInteractions(ai, tts);
        // Ready as soon as TTS is: the DB copy is served, nothing is uploaded on the way.
        verify(store).responseDone(eq(job), eq("Hello"), aryEq(new byte[]{1}), isNull());
    }

    @Test void replyIsUploadedSoCurrentAppsGetAPublicLink() throws Exception {
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().id(2L).transcriptText("Hello").responseTextReady(true).build());
        when(azureTts.synthesizeSentence("Hello", "en-US-AvaMultilingualNeural")).thenReturn(new byte[]{1});
        when(cloudinary.uploadFile(any(), eq("video"), eq("speaking/session-1/turn-2"))).thenReturn("https://cdn.test/a.mp3");
        worker.process(job);
        verify(store).responseDone(eq(job), eq("Hello"), aryEq(new byte[]{1}), eq("https://cdn.test/a.mp3"));
    }

    @Test void withoutUploadTheReplyIsServedFromTheDatabase() throws Exception {
        ReflectionTestUtils.setField(worker, "aiAudioUpload", false);
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().id(2L).transcriptText("Hello").responseTextReady(true).build());
        when(azureTts.synthesizeSentence("Hello", "en-US-AvaMultilingualNeural")).thenReturn(new byte[]{1});
        worker.process(job);
        verifyNoInteractions(cloudinary);
        verify(store).responseDone(eq(job), eq("Hello"), aryEq(new byte[]{1}), isNull());
    }

    @Test void retryReadInOneGoDropsSentencesTheFailedAttemptLeft() throws Exception {
        ReflectionTestUtils.setField(worker, "segmentedAudio", true);
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().id(2L).transcriptText("Hello").responseTextReady(true).build());
        when(azureTts.synthesizeSentence("Hello", "en-US-AvaMultilingualNeural")).thenReturn(new byte[]{1});
        worker.process(job);
        var order = inOrder(store);
        order.verify(store).clearSegments(job);
        order.verify(store).responseDone(eq(job), eq("Hello"), aryEq(new byte[]{1}), isNull());
    }

    @Test void segmentedAzureReplyReadsEachSentenceOnItsOwn() throws Exception {
        ReflectionTestUtils.setField(worker, "segmentedAudio", true);
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().id(2L).turnIndex(1).transcriptText("").build());
        when(store.progress(eq(job), anyString())).thenReturn(true);
        when(store.textReady(eq(job), anyString())).thenReturn(true);
        when(store.segmentReady(eq(job), anyInt(), any())).thenReturn(true);
        when(ai.reply(any(), anyList(), any())).thenAnswer(call -> {
            java.util.function.Consumer<String> progress = call.getArgument(2);
            progress.accept("Sure, one cheeseburger coming up. Any");
            return "Sure, one cheeseburger coming up. Anything else?";
        });
        when(azureTts.synthesizeSentence(anyString(), eq("en-US-AvaMultilingualNeural"))).thenReturn(new byte[]{1}, new byte[]{2});
        when(store.joinedSegments(2L)).thenReturn(new byte[]{1, 2});

        worker.process(job);

        verify(azureTts).synthesizeSentence("Sure, one cheeseburger coming up.", "en-US-AvaMultilingualNeural");
        verify(azureTts).synthesizeSentence("Anything else?", "en-US-AvaMultilingualNeural");
        verify(store).responseDone(eq(job), eq("Sure, one cheeseburger coming up. Anything else?"), aryEq(new byte[]{1, 2}), isNull());
        verifyNoInteractions(tts);
    }

    @Test void segmentedReplyReadsEachSentenceWhileItIsWrittenAndJoinsThem() throws Exception {
        ReflectionTestUtils.setField(worker, "segmentedAudio", true);
        ReflectionTestUtils.setField(worker, "ttsProvider", "elevenlabs");
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().id(2L).turnIndex(1).transcriptText("").build());
        when(store.progress(eq(job), anyString())).thenReturn(true);
        when(store.textReady(eq(job), anyString())).thenReturn(true);
        when(store.segmentReady(eq(job), anyInt(), any())).thenReturn(true);
        when(ai.reply(any(), anyList(), any())).thenAnswer(call -> {
            java.util.function.Consumer<String> progress = call.getArgument(2);
            progress.accept("Sure, one cheeseburger coming up. Any");
            progress.accept("Sure, one cheeseburger coming up. Anything else?");
            return "Sure, one cheeseburger coming up. Anything else?";
        });
        when(tts.generateAudioStream("Sure, one cheeseburger coming up.", null, null)).thenReturn(new byte[]{1});
        when(tts.generateAudioStream("Anything else?", null, "Sure, one cheeseburger coming up.")).thenReturn(new byte[]{2});
        when(store.joinedSegments(2L)).thenReturn(new byte[]{1, 2});

        worker.process(job);

        var order = inOrder(store);
        order.verify(store).clearSegments(job);
        order.verify(store).segmentReady(eq(job), eq(0), aryEq(new byte[]{1}));
        order.verify(store).segmentReady(eq(job), eq(1), aryEq(new byte[]{2}));
        order.verify(store).responseDone(eq(job), eq("Sure, one cheeseburger coming up. Anything else?"), aryEq(new byte[]{1, 2}), isNull());
        verify(tts, never()).generateAudioStream(anyString(), isNull());
    }

    @Test void segmentedReplyFailsTheJobWithTheProvidersErrorWhenASentenceCannotBeRead() throws Exception {
        ReflectionTestUtils.setField(worker, "segmentedAudio", true);
        ReflectionTestUtils.setField(worker, "ttsProvider", "elevenlabs");
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().id(2L).turnIndex(1).transcriptText("").build());
        when(store.progress(eq(job), anyString())).thenReturn(true);
        when(store.textReady(eq(job), anyString())).thenReturn(true);
        when(ai.reply(any(), anyList(), any())).thenReturn("Anything else for you today?");
        when(tts.generateAudioStream(anyString(), isNull(), any()))
                .thenThrow(com.example.english_app.exception.ErrorCode.SPEAKING_TTS_UNAVAILABLE.toException());

        assertThatThrownBy(() -> worker.process(job))
                .isInstanceOf(com.example.english_app.exception.AppException.class);
        verify(store, never()).responseDone(any(), anyString(), any(), any());
    }

    @Test void elevenLabsVoiceCanStillBeChosen() throws Exception {
        ReflectionTestUtils.setField(worker, "ttsProvider", "elevenlabs");
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().transcriptText("Hello").responseTextReady(true).build());
        when(tts.generateAudioStream("Hello", null, null)).thenReturn(new byte[]{2});
        worker.process(job);
        verifyNoInteractions(azureTts);
        verify(store).responseDone(eq(job), eq("Hello"), aryEq(new byte[]{2}), isNull());
    }

    @Test void lostLeaseDoesNotStartTts() throws Exception {
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().turnIndex(1).transcriptText("").build());
        when(ai.reply(any(), anyList(), any())).thenReturn("Hello");
        when(store.textReady(job, "Hello")).thenReturn(false);
        worker.process(job);
        verifyNoInteractions(tts, azureTts);
        verify(store, never()).responseDone(any(), anyString(), any(), any());
    }

    @Test void providerFailureIsNotSuccessfulDialogue() throws Exception {
        var job = job("RESPONSE");
        when(store.turn(2L)).thenReturn(SpeakingTurn.builder().turnIndex(1).transcriptText("").build());
        when(ai.reply(any(), anyList(), any())).thenThrow(new java.io.IOException("unavailable"));
        assertThatThrownBy(() -> worker.process(job)).isInstanceOf(java.io.IOException.class);
        verify(store, never()).responseDone(any(), anyString(), any(), any());
        verifyNoInteractions(tts, azureTts);
    }

    @Test void turnEvaluationGetsTheLineTheLearnerAnswered() throws Exception {
        var job = job("TURN_EVALUATION");
        SpeakingTurn answer = SpeakingTurn.builder().id(2L).turnIndex(4).speaker(SpeakerRole.STUDENT)
                .transcriptText("Fine, thanks.").build();
        when(store.turn(2L)).thenReturn(answer);
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(
                SpeakingTurn.builder().turnIndex(1).speaker(SpeakerRole.AI).transcriptText("Welcome!").build(),
                SpeakingTurn.builder().turnIndex(3).speaker(SpeakerRole.AI).transcriptText("How are you?").build(),
                answer,
                SpeakingTurn.builder().turnIndex(5).speaker(SpeakerRole.AI).transcriptText("Great!").build()));
        when(ai.evaluateTurn(answer, "A2", "How are you?")).thenReturn(json.read("{}"));

        worker.process(job);

        verify(ai).evaluateTurn(answer, "A2", "How are you?");
    }

    @Test void evaluationWaitsForInFlightDialogue() throws Exception {
        var job = job("SESSION_EVALUATION");
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(SpeakingTurn.builder().speaker(SpeakerRole.STUDENT).status("PENDING").build()));
        worker.process(job);
        verify(store).defer(job);
        verifyNoInteractions(ai);
    }

    @Test void failedTurnMakesReportRetryableWithoutInventedGrade() throws Exception {
        var job = job("SESSION_EVALUATION");
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(SpeakingTurn.builder().speaker(SpeakerRole.AI).status("FAILED").build()));
        worker.process(job);
        verify(store).reportBlocked(job);
        verifyNoInteractions(ai);
    }

    @Test void reportDoesNotWaitForThePartnersVoice() throws Exception {
        var job = job("SESSION_EVALUATION");
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(
                SpeakingTurn.builder().speaker(SpeakerRole.STUDENT).status("COMPLETED")
                        .evaluationStatus("COMPLETED").audioMetricsJson("{\"wordCount\":4}").build(),
                SpeakingTurn.builder().speaker(SpeakerRole.AI).status("PENDING").responseTextReady(true)
                        .transcriptText("Great!").evaluationStatus("NOT_APPLICABLE").build()));
        when(ai.evaluateGoals(any(), anyList())).thenReturn(json.read("{\"task_completion_score\":80}"));

        worker.process(job);

        verify(ai).evaluateGoals(any(), anyList());
        verify(store, never()).defer(any());
    }

    @Test void partnerVoiceFailureAfterItsTextDoesNotBlockTheReport() throws Exception {
        var job = job("SESSION_EVALUATION");
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(
                SpeakingTurn.builder().speaker(SpeakerRole.STUDENT).status("COMPLETED")
                        .evaluationStatus("COMPLETED").audioMetricsJson("{\"wordCount\":4}").build(),
                SpeakingTurn.builder().speaker(SpeakerRole.AI).status("FAILED").responseTextReady(true)
                        .transcriptText("Great!").evaluationStatus("NOT_APPLICABLE").build()));
        when(ai.evaluateGoals(any(), anyList())).thenReturn(json.read("{\"task_completion_score\":80}"));

        worker.process(job);

        verify(store, never()).reportBlocked(any());
        verify(store).reportDone(eq(job), any(), isNull(), isNull());
    }

    @Test void missingDurationNeverProducesFluency100OrIntonationGrade() throws Exception {
        var job = job("SESSION_EVALUATION");
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(SpeakingTurn.builder().speaker(SpeakerRole.STUDENT)
                .status("COMPLETED").evaluationStatus("COMPLETED").audioMetricsJson("{\"wordCount\":4}").build()));
        when(ai.evaluateGoals(any(), anyList())).thenReturn(json.read("{\"task_completion_score\":100}"));
        worker.process(job);
        verify(store).reportDone(eq(job), argThat(r ->
                r.path("fluency").path("scoreStatus").asText().equals("INSUFFICIENT_DATA")
                        && r.path("intonationStatus").asText().equals("NOT_ASSESSED")), isNull(), isNull());
    }

    @Test void silentSkippedTurnNeitherBlocksNorEntersTheReport() throws Exception {
        var job = job("SESSION_EVALUATION");
        SpeakingTurn spoken = SpeakingTurn.builder().speaker(SpeakerRole.STUDENT).status("COMPLETED")
                .evaluationStatus("COMPLETED").audioMetricsJson("{\"wordCount\":4}").build();
        when(store.historyWithoutAudio(1L)).thenReturn(List.of(
                SpeakingTurn.builder().speaker(SpeakerRole.STUDENT).status(SpeakingStore.SKIPPED)
                        .evaluationStatus("NOT_APPLICABLE").build(),
                spoken));
        when(ai.evaluateGoals(any(), anyList())).thenReturn(json.read("{\"task_completion_score\":80}"));

        worker.process(job);

        verify(ai).evaluateGoals(any(), eq(List.of(spoken)));
        verify(store).reportDone(eq(job), any(), isNull(), isNull());
        verify(store, never()).defer(any());
        verify(store, never()).reportBlocked(any());
    }

    @Test void finishedJobPullsNextQueuedJobWithoutWaitingForScheduledPoll() {
        ReflectionTestUtils.setField(worker, "poolSize", 1);
        worker.initialize();
        var first = new SpeakingStore.Job(1, 1, 2L, "INPUT", 1, "a");
        var second = new SpeakingStore.Job(2, 1, 3L, "INPUT", 1, "b");
        when(store.claim()).thenReturn(first, second, null);
        when(store.exhausted(any())).thenReturn(true);

        worker.poll();

        verify(store, timeout(2000)).failed(eq(second), any());
        verify(store).failed(eq(first), any());
    }

    @Test void newJobWakesWorkerOnlyAfterCommit() throws Exception {
        var listener = SpeakingWorker.class.getMethod("triggerOnNewJob", SpeakingJobCreatedEvent.class)
                .getAnnotation(TransactionalEventListener.class);
        assertThat(listener).isNotNull();
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
    }
}
