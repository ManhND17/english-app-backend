package com.example.english_app.service.speaking;

import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Read-only subscription: reconnecting never schedules an AI request.
 * Events carry replaceable turn snapshots, including on retry/reconnect.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiStreamingService {

    private final SpeakingSessionService sessions;
    private final SpeakingAccess access;
    private final ObjectMapper objectMapper;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Semaphore clients = new Semaphore(64);

    public SseEmitter streamResponse(Long id) {
        Long userId = access.userId();
        sessions.checkOwnership(id, userId);

        if (!clients.tryAcquire()) {
            throw ErrorCode.SPEAKING_UNAVAILABLE.toException();
        }

        var emitter = new SseEmitter(120_000L);
        var stopped = new AtomicBoolean();

        emitter.onCompletion(() -> stopped.set(true));
        emitter.onTimeout(() -> stopped.set(true));
        emitter.onError(e -> stopped.set(true));

        executor.submit(() -> {
            try {
                Map<Long, String> sent = new HashMap<>();
                Set<Long> textFinalSent = new HashSet<>();
                Map<Long, String> audioSent = new HashMap<>();
                Map<Long, Integer> segmentsSent = new HashMap<>();
                boolean doneSent = false;
                String sessionSignature = null;
                long nextHeartbeat = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(115);

                while (!stopped.get() && System.nanoTime() < deadline) {
                    var snapshot = sessions.streamingSnapshot(id, userId);
                    var report = snapshot.report();
                    var finalizedAiTurns = snapshot.finalizedAiTurnIds();
                    String nextSessionSignature = report.getStatus();
                    if (!nextSessionSignature.equals(sessionSignature)) {
                        emitter.send(SseEmitter.event().name("session").data(
                                Map.of("sessionId", id, "status", report.getStatus())));
                        sessionSignature = nextSessionSignature;
                    }

                    for (var turn : report.getTurns()) {
                        String signature = objectMapper.writeValueAsString(turn);
                        if (!signature.equals(sent.put(turn.getId(), signature))) {
                            String event = turn.getSpeaker() == SpeakerRole.STUDENT ? "transcript" : "text";
                            emitter.send(SseEmitter.event().name(event).data(turn));
                        }
                        if (turn.getSpeaker() == SpeakerRole.AI && finalizedAiTurns.contains(turn.getId())
                                && textFinalSent.add(turn.getId())) {
                            emitter.send(SseEmitter.event().name("text-final").data(turn));
                        }
                        // Sentences read so far, each once and in order, so the app can start playing the reply early.
                        int segments = snapshot.audioSegments().getOrDefault(turn.getId(), 0);
                        for (int index = segmentsSent.getOrDefault(turn.getId(), 0); index < segments; index++) {
                            emitter.send(SseEmitter.event().name("audio-segment").data(Map.of(
                                    "turnId", turn.getId(), "segmentIndex", index,
                                    "audioUrl", segmentUrl(id, turn.getId(), index))));
                            segmentsSent.put(turn.getId(), index + 1);
                        }
                        if ("COMPLETED".equals(turn.getStatus()) && turn.getAudioUrl() != null
                                && turn.getSpeaker() == SpeakerRole.AI
                                && !turn.getAudioUrl().equals(audioSent.put(turn.getId(), turn.getAudioUrl()))) {
                            // segmentCount: how many audio-segment events make up this reply (0 = read in one go).
                            emitter.send(SseEmitter.event().name("audio").data(
                                    Map.of("turnId", turn.getId(), "audioUrl", turn.getAudioUrl(), "segmentCount", segments)));
                        }
                    }

                    var failedTurn = report.getTurns().stream().filter(t -> "FAILED".equals(t.getStatus()))
                            .findFirst().orElse(null);
                    var last = report.getTurns().isEmpty() ? null : report.getTurns().getLast();
                    // After /end the stream stays open while the report is made, so the app sees the session event
                    // with COMPLETED (or EVALUATION_FAILED) without polling /report. A finished session closes it.
                    boolean grading = "EVALUATING".equals(report.getStatus());
                    boolean finished = "COMPLETED".equals(report.getStatus())
                            || "EVALUATION_FAILED".equals(report.getStatus()) || "CANCELLED".equals(report.getStatus());

                    if (failedTurn != null && !grading) {
                        emitter.send(SseEmitter.event().name("error").data(Map.of(
                                "sessionId", id, "turnId", failedTurn.getId(),
                                "errorCode", failedTurn.getErrorCode() == null ? "PROCESSING_FAILED" : failedTurn.getErrorCode())));
                        break;
                    }
                    // A silent or unreadable recording gets no reply; without this the app waited for one until timeout.
                    if (last != null && last.getSpeaker() == SpeakerRole.STUDENT
                            && SpeakingStore.SKIPPED.equals(last.getStatus())
                            && !grading) {
                        emitter.send(SseEmitter.event().name("error").data(Map.of(
                                "sessionId", id, "turnId", last.getId(),
                                "errorCode", last.getErrorCode() == null ? "SPEAKING_AUDIO_NO_SPEECH" : last.getErrorCode())));
                        break;
                    }
                    if (!doneSent && last != null && last.getSpeaker() == SpeakerRole.AI && "COMPLETED".equals(last.getStatus())) {
                        emitter.send(SseEmitter.event().name("done").data(Map.of("sessionId", id, "turnId", last.getId())));
                        doneSent = true;
                    }
                    if (finished || (doneSent && !grading)) {
                        break;
                    }

                    if (System.nanoTime() >= nextHeartbeat) {
                        emitter.send(SseEmitter.event().comment("heartbeat"));
                        nextHeartbeat = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
                    }

                    Thread.sleep(300);
                }
                emitter.complete();
            } catch (Exception e) {
                log.error("Error streaming speaking session response for sessionId={}", id, e);
                if (!stopped.get()) {
                    emitter.completeWithError(e);
                }
            } finally {
                clients.release();
            }
        });

        return emitter;
    }

    private static String segmentUrl(Long sessionId, Long turnId, int index) {
        return "/api/v1/speaking-session/" + sessionId + "/turns/" + turnId + "/audio/segments/" + index;
    }

    @PreDestroy
    public void close() {
        executor.shutdownNow();
    }
}
