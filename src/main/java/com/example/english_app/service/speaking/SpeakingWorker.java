package com.example.english_app.service.speaking;

import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.example.english_app.service.integration.TtsGenerationService;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Component
@RequiredArgsConstructor
@Slf4j
public class SpeakingWorker {

    private final SpeakingStore store;
    private final SpeakingJson json;
    private final SpeakingAiClient ai;
    private final SpeakingTranscriber transcriber;
    private final AudioMetricsService metrics;
    private final TtsGenerationService tts;
    private final AzureTtsService azureTts;
    private final CloudinaryService cloudinary;

    private static final String ELEVENLABS = "elevenlabs";

    /** Voice of the partner: azure (Azure Speech) or elevenlabs. */
    @Value("${speaking.tts-provider:azure}")
    private String ttsProvider = "azure";

    @Value("${speaking.azure-voice:en-US-AvaMultilingualNeural}")
    private String azureVoice = "en-US-AvaMultilingualNeural";

    @Value("${speaking.worker.pool-size:4}")
    private int poolSize;

    /** Read the reply aloud sentence by sentence while it is written (needs an app that plays audio-segment). */
    @Value("${speaking.segmented-audio:false}")
    private boolean segmentedAudio;

    /**
     * Upload the partner's voice to Cloudinary, so audioUrl is a public link (what current app builds play). Off, the
     * reply is ready about 2 s sooner and audioUrl is the BE path /turns/{turnId}/audio, which needs the Bearer token.
     */
    @Value("${speaking.ai-audio-upload:true}")
    private boolean aiAudioUpload = true;

    private ExecutorService workers;
    private final AtomicInteger active = new AtomicInteger();

    @jakarta.annotation.PostConstruct
    void initialize() {
        workers = Executors.newFixedThreadPool(poolSize);
    }

    // Fallback only: new jobs wake the worker after commit, and a finished job pulls the next one.
    @Scheduled(fixedDelayString = "${speaking.worker.poll-ms:5000}")
    public synchronized void poll() {
        while (active.get() < poolSize) {
            SpeakingStore.Job job = store.claim();
            if (job == null) {
                return;
            }
            active.incrementAndGet();
            workers.submit(() -> {
                try {
                    log.info("Speaking job started jobId={} sessionId={} turnId={} kind={} attempt={} lease={}",
                            job.id(), job.sessionId(), job.turnId(), job.kind(), job.attempts(), job.token());
                    process(job);
                    log.info("Speaking job handled jobId={} sessionId={} attempt={}", job.id(), job.sessionId(), job.attempts());
                } catch (Exception e) {
                    log.warn("Speaking job failed jobId={} sessionId={} kind={} attempt={} error={}",
                            job.id(), job.sessionId(), job.kind(), job.attempts(), e.getClass().getSimpleName());
                    try {
                        store.failed(job, e);
                    } catch (Exception persistenceFailure) {
                        log.error("Cannot persist job failure jobId={} error={}; lease recovery will retry",
                                job.id(), persistenceFailure.getClass().getSimpleName());
                    }
                } finally {
                    active.decrementAndGet();
                    pollNext();
                }
            });
        }
    }

    // AFTER_COMMIT: the job row is only visible to claim() once the enqueuing transaction commits.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Async
    public void triggerOnNewJob(SpeakingJobCreatedEvent ignored) {
        poll();
    }

    private void pollNext() {
        try {
            poll();
        } catch (Exception e) {
            log.warn("Speaking worker could not claim the next job error={}; scheduled poll will retry",
                    e.getClass().getSimpleName());
        }
    }

    void process(SpeakingStore.Job job) throws Exception {
        if (store.exhausted(job)) {
            store.failed(job, new IllegalStateException("Retry budget exhausted after lease expiry"));
            return;
        }
        JsonNode scenario = json.read(store.session(job.sessionId()).getScenarioSnapshotJson());

        switch (job.kind()) {
            case "INPUT" -> {
                SpeakingTurn turn = store.turn(job.turnId());
                String transcript = turn.getTranscriptText();
                Double duration = null;

                if (turn.getAudioData() != null) {
                    SpeakingAiClient.Transcription result = transcriber.transcribe(turn.getAudioData(), turn.getAudioContentType());
                    transcript = result.text();
                    duration = result.durationSeconds();
                }

                store.inputDone(job, transcript, json.encode(metrics.analyze(turn.getAudioData(), transcript, duration)));
            }
            case "RESPONSE" -> {
                SpeakingTurn turn = store.turn(job.turnId());
                // Persisted text is reusable if a previous attempt only failed in TTS.
                String text = turn.getTranscriptText();

                if (segmentedAudio && !turn.isResponseTextReady()) {
                    replySentenceBySentence(job, scenario, turn);
                    return;
                }

                if (!turn.isResponseTextReady()) {
                    List<SpeakingTurn> history = previousTurns(job, turn);

                    text = ai.reply(scenario, history, partial -> {
                        if (!store.progress(job, partial)) {
                            throw new IllegalStateException("Lease lost");
                        }
                    });
                    if (!store.textReady(job, text)) return;
                }

                byte[] audio = speak(text);
                if (audio == null || audio.length == 0) {
                    throw new IllegalStateException("Empty TTS audio");
                }
                if (segmentedAudio) {
                    // A failed sentence-by-sentence attempt may have left sentences behind; this reply is read in one go.
                    store.clearSegments(job);
                }
                store.responseDone(job, text, audio, uploadIfEnabled(job, turn.getId(), audio));
            }
            case "TURN_EVALUATION" -> {
                SpeakingTurn turn = store.turn(job.turnId());
                // The partner's line the learner answered gives the evaluator context for short answers.
                String aiLine = store.historyWithoutAudio(job.sessionId()).stream()
                        .filter(t -> t.getSpeaker() == SpeakerRole.AI && t.getTurnIndex() < turn.getTurnIndex())
                        .reduce((first, second) -> second)
                        .map(SpeakingTurn::getTranscriptText)
                        .orElse(null);
                JsonNode evaluation = ai.evaluateTurn(turn, scenario.path("cefr").asText(), aiLine);
                store.evaluationDone(job, evaluation);
            }
            case "SESSION_EVALUATION" -> {
                // Silent (skipped) turns are not part of the conversation the learner is graded on.
                List<SpeakingTurn> history = SpeakingStore.spoken(store.historyWithoutAudio(job.sessionId()));
                List<SpeakingTurn> studentTurns = history.stream()
                        .filter(t -> t.getSpeaker() == SpeakerRole.STUDENT)
                        .toList();

                // The report needs the partner's words, not its voice: an AI line with final text counts as done.
                // Must match SpeakingJobRepository.findEligibleForUpdate.
                if (history.stream().anyMatch(t -> "FAILED".equals(t.getStatus()) && !hasFinalAiText(t))
                        || studentTurns.stream().anyMatch(t -> "FAILED".equals(t.getEvaluationStatus()))) {
                    store.reportBlocked(job);
                    return;
                }

                if (history.stream().anyMatch(t -> !"COMPLETED".equals(t.getStatus()) && !hasFinalAiText(t))
                        || studentTurns.stream().anyMatch(t -> !"COMPLETED".equals(t.getEvaluationStatus()))) {
                    store.defer(job);
                    return;
                }

                ObjectNode report = (ObjectNode) ai.evaluateGoals(scenario, history);
                int words = 0;
                int fillers = 0;
                int pauses = 0;
                double seconds = 0;
                boolean completeDuration = true;
                boolean completePauses = true;

                for (SpeakingTurn turn : studentTurns) {
                    JsonNode m = json.read(turn.getAudioMetricsJson());
                    words += m.path("wordCount").asInt();
                    fillers += m.path("fillerCount").asInt();

                    if (!m.has("durationSeconds")) {
                        completeDuration = false;
                    } else {
                        seconds += m.path("durationSeconds").asDouble();
                    }

                    if (!m.has("pauseCount")) {
                        completePauses = false;
                    } else {
                        pauses += m.path("pauseCount").asInt();
                    }
                }

                ObjectNode fluency = report.putObject("fluency");
                fluency.put("wordCount", words);
                fluency.put("fillerCount", fillers);
                fluency.put("cefr", scenario.path("cefr").asText());
                fluency.put("scoreStatus", "RUBRIC_NOT_CALIBRATED");

                if (completeDuration && seconds > 0 && words > 0) {
                    fluency.put("durationSeconds", seconds);
                    fluency.put("wpm", 60.0 * words / seconds);
                } else {
                    fluency.put("measurementStatus", "INSUFFICIENT_DATA");
                    fluency.put("scoreStatus", "INSUFFICIENT_DATA");
                }

                if (completePauses) {
                    fluency.put("pauseCount", pauses);
                } else {
                    fluency.put("pauseStatus", "UNAVAILABLE");
                }

                report.put("intonationStatus", "NOT_ASSESSED");
                store.reportDone(job, report, null, null);
            }
            default -> throw new IllegalStateException("Unknown speaking job kind: " + job.kind());
        }
    }

    private byte[] speak(String text) {
        return speak(text, null);
    }

    /** {@code previousText} keeps ElevenLabs' intonation continuous across sentences; Azure reads each on its own. */
    private byte[] speak(String text, String previousText) {
        if (ELEVENLABS.equalsIgnoreCase(ttsProvider)) {
            return tts.generateAudioStream(text, null, previousText);
        }
        return azureTts.synthesizeSentence(text, azureVoice);
    }

    private List<SpeakingTurn> previousTurns(SpeakingStore.Job job, SpeakingTurn turn) {
        return SpeakingStore.spoken(store.historyWithoutAudio(job.sessionId())).stream()
                .filter(t -> t.getTurnIndex() < turn.getTurnIndex())
                .toList();
    }

    /**
     * speaking.segmented-audio: every sentence of the reply is read aloud as soon as the model has written it, while
     * the model writes the next one, and stored as a segment the app can play right away (SSE {@code audio-segment}).
     * Sentences are read one after another on a single thread, so they stay in order and each gets the previous ones
     * as context. When all are read, they are joined into the turn's usual single MP3. A failed sentence fails the job;
     * the retry finds the text ready and reads the whole reply in one go (the ordinary path).
     */
    private void replySentenceBySentence(SpeakingStore.Job job, JsonNode scenario, SpeakingTurn turn) throws Exception {
        List<SpeakingTurn> history = previousTurns(job, turn);
        store.clearSegments(job);

        ReplySentences sentences = new ReplySentences();
        List<Future<?>> reading = new CopyOnWriteArrayList<>();
        StringBuilder alreadyRead = new StringBuilder();
        int[] nextIndex = {0};
        ExecutorService reader = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());
        Consumer<String> readAloud = sentence -> {
            String speakable = SpeakingAiClient.spokenText(sentence);
            if (speakable.isBlank()) return;
            reading.add(reader.submit(() -> {
                byte[] audio = speak(speakable, alreadyRead.isEmpty() ? null : alreadyRead.toString());
                if (audio == null || audio.length == 0) {
                    throw new IllegalStateException("Empty TTS audio");
                }
                if (!store.segmentReady(job, nextIndex[0]++, audio)) {
                    throw new IllegalStateException("Lease lost");
                }
                alreadyRead.append(alreadyRead.isEmpty() ? "" : " ").append(speakable);
                return null;
            }));
        };

        String text;
        try {
            text = ai.reply(scenario, history, partial -> {
                if (!store.progress(job, partial)) {
                    throw new IllegalStateException("Lease lost");
                }
                sentences.completed(partial).forEach(readAloud);
            });
            if (!store.textReady(job, text)) return;
            readAloud.accept(sentences.rest(text));
            for (Future<?> sentence : reading) {
                try {
                    sentence.get();
                } catch (ExecutionException failure) {
                    // Keep the provider's error code (e.g. SPEAKING_TTS_UNAVAILABLE) for the job's failure handling.
                    throw failure.getCause() instanceof Exception cause ? cause : failure;
                }
            }
        } finally {
            reader.shutdownNow();
        }

        byte[] audio = store.joinedSegments(turn.getId());
        if (audio.length == 0) {
            throw new IllegalStateException("Empty TTS audio");
        }
        store.responseDone(job, text, audio, uploadIfEnabled(job, turn.getId(), audio));
    }

    /** Cloudinary link of the reply when speaking.ai-audio-upload is on; null serves the DB copy instead. */
    private String uploadIfEnabled(SpeakingStore.Job job, Long turnId, byte[] audio) {
        if (!aiAudioUpload) {
            return null;
        }
        try {
            return cloudinary.uploadFile(audio, "video", "speaking/session-" + job.sessionId() + "/turn-" + turnId);
        } catch (RuntimeException uploadFailure) {
            // Keep the DB copy usable when Cloudinary is temporarily unavailable.
            log.warn("Speaking audio upload failed sessionId={} turnId={} error={}",
                    job.sessionId(), turnId, uploadFailure.getClass().getSimpleName());
            return null;
        }
    }

    private static boolean hasFinalAiText(SpeakingTurn turn) {
        return turn.getSpeaker() == SpeakerRole.AI && turn.isResponseTextReady();
    }

    @PreDestroy
    public void close() {
        if (workers != null) workers.shutdownNow();
    }
}
