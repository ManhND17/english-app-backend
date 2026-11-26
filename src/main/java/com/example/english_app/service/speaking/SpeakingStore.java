package com.example.english_app.service.speaking;

import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import java.time.LocalDate;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.example.english_app.entity.speaking.SpeakingStartRequest;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.speaking.SpeakingStartRequestRepository;
import com.example.english_app.repository.speaking.SpeakingTurnRepository;
import com.example.english_app.repository.speaking.SpeakingTurnSummary;
import com.example.english_app.repository.speaking.SpeakingTurnAudioSegmentRepository;
import com.example.english_app.repository.speaking.SpeakingJobRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.speaking.SpeakingRewardRepository;
import com.example.english_app.repository.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.service.classroom.CourseContentAccess;
import com.example.english_app.service.gamification.XpLedgerService;
import com.example.english_app.service.systemsetting.SystemSettingService;
import com.example.english_app.service.systemsetting.config.SpeakingXpConfig;
import java.io.ByteArrayOutputStream;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Short database transactions only; all provider calls run outside these methods.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpeakingStore {

    private final SpeakingSessionRepository sessions;
    private final SpeakingScenarioRepository scenarios;
    private final SpeakingStartRequestRepository startRequests;
    private final SpeakingTurnRepository turns;
    private final UserRepository users;
    private final SpeakingJobRepository jobs;
    private final SpeakingRewardRepository rewards;
    private final StudentStatRepository stats;
    private final XpLedgerService xpLedger;
    private final SpeakingJson json;
    private final ApplicationEventPublisher publisher;
    private final LearningActivityEvents learningActivityEvents;
    private final SpeakingTurnAudioSegmentRepository segments;
    private final CourseContentAccess courseContentAccess;
    private final SystemSettingService systemSettings;

    /** A turn whose recording held no speech: ignored by the conversation and the report; the learner speaks again. */
    public static final String SKIPPED = "SKIPPED";

    /** Attempts one job may use in total, retries included: the first 3 plus two learner retries of 3 each. */
    static final int MAX_JOB_ATTEMPTS = 9;

    /** Learner turns allowed in this session, or {@code null} when unlimited (system scenarios). */
    public Integer studentTurnLimit(SpeakingSession s) {
        JsonNode limit = json.read(s.getScenarioSnapshotJson()).path("studentTurnLimit");
        return limit.isIntegralNumber() ? limit.intValue() : null;
    }

    public SpeakingSession owned(Long id, Long userId) {
        SpeakingSession s = sessions.findById(id).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
        if (!s.getStudent().getId().equals(userId)) {
            throw ErrorCode.SESSION_NOT_FOUND.toException();
        }
        return s;
    }

    private SpeakingSession lockOwned(Long id, Long userId) {
        SpeakingSession s = sessions.lockById(id).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
        if (!s.getStudent().getId().equals(userId)) {
            throw ErrorCode.SESSION_NOT_FOUND.toException();
        }
        return s;
    }

    private void ongoing(SpeakingSession s) {
        if (!"ONGOING".equals(s.getStatus())) {
            throw ErrorCode.SPEAKING_CONFLICT.toException();
        }
    }

    /** The learner has left the conversation (ended, being or already graded, or cancelled). */
    private static boolean ended(SpeakingSession s) {
        return s.getStatus() != null && !"ONGOING".equals(s.getStatus());
    }

    public List<SpeakingTurn> history(Long id) {
        return turns.findBySessionIdOrderByTurnIndexAscIdAsc(id);
    }

    /** {@link #history} without the recorded audio: for the streaming snapshot, polled every 300 ms per client. */
    public List<SpeakingTurnSummary> historySummaries(Long id) {
        return turns.findSummariesBySessionId(id);
    }

    /**
     * {@link #history} as detached, read-only turns without the recorded audio (up to 5 MB per turn): for listings and
     * worker steps that only need text, statuses and metrics. Never save these.
     */
    public List<SpeakingTurn> historyWithoutAudio(Long id) {
        return historySummaries(id).stream().map(SpeakingTurnSummary::toTurn).toList();
    }

    /** Turns that take part in the conversation and the report: everything except skipped (silent) turns. */
    public static List<SpeakingTurn> spoken(List<SpeakingTurn> history) {
        return history.stream().filter(t -> !SKIPPED.equals(t.getStatus())).toList();
    }

    public SpeakingSession recover(Long userId, String key) {
        return startRequests.findByStudentIdAndRequestKey(userId, key)
                .map(SpeakingStartRequest::getSession)
                .filter(s -> s.getStudent().getId().equals(userId))
                .orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
    }

    public List<SpeakingSession> activeSessions(Long userId) {
        return sessions.findTop20ByStudentIdAndStatusInOrderByStartedAtDescIdDesc(userId,
                List.of("ONGOING", "EVALUATING", "EVALUATION_FAILED"));
    }

    /**
     * Ended sessions the learner spoke in: graded (COMPLETED), still being graded (EVALUATING) or whose grading
     * failed (EVALUATION_FAILED). Ongoing sessions and sessions left before speaking (CANCELLED) are not history.
     */
    public Page<SpeakingSession> reports(Long userId, Pageable pageable) {
        return sessions.findByStudentIdAndStatusIn(userId, HISTORY_STATUSES, pageable);
    }

    static final List<String> HISTORY_STATUSES = List.of("COMPLETED", "EVALUATING", "EVALUATION_FAILED");

    /**
     * @param customTurnLimit learner turns allowed in a session of a learner-created scenario (from the user's plan);
     *                        system scenarios are not limited.
     */
    public SpeakingSession start(Long userId, Integer scenarioId, String requestKey, int customTurnLimit) {
        int claimed = startRequests.claim(userId, requestKey, scenarioId);
        if (claimed == 0) {
            var existing = startRequests.findByStudentIdAndRequestKey(userId, requestKey)
                    .orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
            if (!scenarioId.equals(existing.getScenario().getId()) || existing.getSession() == null) {
                throw ErrorCode.SPEAKING_CONFLICT.toException();
            }
            return sessions.findById(existing.getSession().getId())
                    .orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
        }

        SpeakingScenario scenario = scenarios.findById(scenarioId)
                .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                .filter(s -> s.getTopic() == null || Boolean.TRUE.equals(s.getTopic().getIsActive()))
                .filter(s -> s.usableBy(userId))
                // A course-library scenario is practised only through an open assignment of the learner's course.
                .filter(s -> courseContentAccess.usable(userId, s.getContentScope(),
                        ModuleType.SPEAKING, s.getId().longValue()))
                .orElseThrow(ErrorCode.SCENARIO_NOT_FOUND::toException);

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("prompt", scenario.getAiSystemPrompt());
        snapshot.put("context", scenario.getContextDescription());
        snapshot.put("persona", scenario.getAiRoleName());
        snapshot.put("goal", scenario.getGoalDescription());
        snapshot.put("cefr", scenario.getCefrLevel().name());
        snapshot.put("hints", json.read(scenario.getHintPhrasesJson()));
        if (scenario.isCustom()) {
            snapshot.put("custom", true);
            snapshot.put("studentTurnLimit", customTurnLimit);
        }

        SpeakingSession s = sessions.saveAndFlush(SpeakingSession.builder()
                .student(users.getReferenceById(userId))
                .scenario(scenario)
                .scenarioSnapshotJson(json.encode(snapshot))
                .build());

        SpeakingTurn greeting = turns.saveAndFlush(SpeakingTurn.builder()
                .session(s)
                .turnIndex(1)
                .speaker(SpeakerRole.AI)
                .transcriptText("")
                .evaluationStatus("NOT_APPLICABLE")
                .build());

        enqueue(s.getId(), greeting.getId(), "RESPONSE");
        startRequests.bindSession(userId, requestKey, s);
        return s;
    }

    public void attachAudioUrl(Long id, Long userId, Long turnId, String audioUrl) {
        lockOwned(id, userId);
        // Never load and save the turn here: the request still holds the copy from submit(), and the worker may
        // have completed the turn meanwhile.
        turns.attachAudioUrl(id, turnId, audioUrl);
    }

    public SpeakingTurn submit(Long id, Long userId, String key, String hash, byte[] audio, String mime, String text) {
        return submit(id, userId, key, hash, audio, mime, text, null);
    }

    public SpeakingTurn submit(Long id, Long userId, String key, String hash, byte[] audio, String mime, String text, String audioUrl) {
        SpeakingSession s = lockOwned(id, userId);
        var existing = turns.findBySessionIdAndRequestKey(id, key);
        if (existing.isPresent()) {
            if (!hash.equals(existing.get().getInputHash())) {
                throw ErrorCode.SPEAKING_CONFLICT.toException();
            }
            return existing.get();
        }

        ongoing(s);
        List<SpeakingTurn> history = historyWithoutAudio(id);
        if (history.size() >= 201 || history.stream()
                .anyMatch(t -> !"COMPLETED".equals(t.getStatus()) && !SKIPPED.equals(t.getStatus()))) {
            throw ErrorCode.SPEAKING_CONFLICT.toException();
        }
        Integer turnLimit = studentTurnLimit(s);
        long studentTurns = spoken(history).stream().filter(t -> t.getSpeaker() == SpeakerRole.STUDENT).count();
        if (turnLimit != null && studentTurns >= turnLimit) {
            // The limit is fixed when the session starts, so upgrading now would not add turns to it.
            throw new AppException(ErrorCode.SPEAKING_TURN_LIMIT_REACHED, new LimitDetails(LimitType.SESSION_TURNS,
                    null, turnLimit, (int) studentTurns, null, null));
        }

        int nextTurnIndex = history.stream()
                .mapToInt(SpeakingTurn::getTurnIndex)
                .max()
                .orElse(0) + 1;

        SpeakingTurn t = turns.saveAndFlush(SpeakingTurn.builder()
                .session(s)
                .turnIndex(nextTurnIndex)
                .speaker(SpeakerRole.STUDENT)
                .requestKey(key)
                .inputHash(hash)
                .audioData(audio)
                .audioContentType(mime)
                .audioUrl(audioUrl)
                .recordedAt(audio == null ? null : LocalDateTime.now())
                .audioAnalysisStatus(audio == null ? "INSUFFICIENT_DATA" : "PENDING")
                .audioStatus(audio == null ? "NOT_APPLICABLE" : "READY")
                .transcriptText(text == null ? "" : text)
                .build());

        enqueue(id, t.getId(), "INPUT");
        return t;
    }

    public JsonNode hint(Long id, Long userId, String key) {
        SpeakingSession s = lockOwned(id, userId);
        JsonNode hints = json.read(s.getScenarioSnapshotJson()).path("hints");
        if (!hints.isArray() || hints.size() > 5) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        if (hints.isEmpty()) {
            // A learner-created scenario may have no hints; nothing was shown, so nothing is counted.
            return hints;
        }

        ArrayNode keys = (ArrayNode) json.read(s.getHintRequestsJson());
        if (StreamSupport.stream(keys.spliterator(), false).anyMatch(n -> n.asText().equals(key))) {
            return hints;
        }

        ongoing(s);
        if (keys.size() >= 100) {
            throw ErrorCode.SPEAKING_CONFLICT.toException();
        }

        keys.add(key);
        s.setHintRequestsJson(json.encode(keys));
        s.setHintUsedCount((short) keys.size());
        return hints;
    }

    public SpeakingSession end(Long id, Long userId) {
        SpeakingSession s = lockOwned(id, userId);
        if (!"ONGOING".equals(s.getStatus())) {
            return s;
        }

        List<SpeakingTurn> history = spoken(historyWithoutAudio(id));
        skipUnstartedReplies(history);
        if (history.stream().noneMatch(t -> t.getSpeaker() == SpeakerRole.STUDENT)) {
            // A session the learner leaves before speaking is still terminal, but it must not
            // schedule evaluation, award XP, or appear in the report history.
            s.setStatus("CANCELLED");
            s.setEndedAt(LocalDateTime.now());
            return s;
        }

        s.setStatus("EVALUATING");
        s.setEndedAt(LocalDateTime.now());
        enqueue(id, null, "SESSION_EVALUATION");
        return s;
    }

    /**
     * The learner left: a partner reply no worker has started is never heard, so its job is cancelled and the turn
     * set aside (SKIPPED) instead of spending an AI call and TTS on it, and without the report waiting for it. A reply
     * already running finishes normally (its job cannot be cancelled).
     */
    private void skipUnstartedReplies(List<SpeakingTurn> history) {
        for (SpeakingTurn reply : history) {
            if (reply.getSpeaker() != SpeakerRole.AI || "COMPLETED".equals(reply.getStatus())
                    || reply.isResponseTextReady() || reply.getId() == null) {
                continue;
            }
            if (jobs.cancelPending(reply.getId(), "RESPONSE") > 0) {
                SpeakingTurn turn = turn(reply.getId());
                turn.setStatus(SKIPPED);
                turn.setEvaluationStatus("NOT_APPLICABLE");
            }
        }
    }

    public void retry(Long id, Long userId) {
        retry(id, userId, null);
    }

    public void retry(Long id, Long userId, Long turnId) {
        SpeakingSession s = lockOwned(id, userId);
        if (turnId != null && historySummaries(id).stream().noneMatch(t -> t.id().equals(turnId))) {
            throw ErrorCode.SESSION_NOT_FOUND.toException();
        }
        if ("COMPLETED".equals(s.getStatus())) {
            return;
        }

        // Every retry buys 3 more provider calls per failed job; cap them so a broken turn cannot be retried forever.
        int reset = jobs.resetFailed(id, turnId, MAX_JOB_ATTEMPTS);
        if (reset == 0 && jobs.countFailed(id, turnId) > 0) {
            throw ErrorCode.SPEAKING_RETRY_LIMIT_REACHED.toException();
        }
        for (SpeakingTurn t : history(id)) {
            if (turnId != null && !turnId.equals(t.getId())) continue;
            if ("FAILED".equals(t.getStatus())) {
                t.setStatus("PENDING");
                t.setErrorCode(null);
            }
            if (turnId == null || turnId.equals(t.getId())) {
                if (t.getSpeaker() == SpeakerRole.AI && "FAILED".equals(t.getAudioStatus())) {
                    t.setAudioStatus("PENDING");
                    t.setAudioErrorCode(null);
                }
                if (t.getSpeaker() == SpeakerRole.STUDENT && "FAILED".equals(t.getAudioAnalysisStatus())) {
                    t.setAudioAnalysisStatus("PENDING");
                    t.setAudioErrorCode(null);
                }
            }
            if ("FAILED".equals(t.getEvaluationStatus())) {
                t.setEvaluationStatus("PENDING");
                t.setErrorCode(null);
            }
        }
        if ("EVALUATION_FAILED".equals(s.getStatus()) || "FAILED".equals(s.getStatus())) {
            s.setStatus("EVALUATING");
        }
        // Reset jobs are new work for the worker, exactly like enqueue(); without this they waited for the
        // scheduled fallback poll.
        publisher.publishEvent(new SpeakingJobCreatedEvent(this));
    }

    private void enqueue(Long sessionId, Long turnId, String kind) {
        jobs.enqueue(sessionId, turnId, kind);
        publisher.publishEvent(new SpeakingJobCreatedEvent(this));
    }

    public record Job(
            long id,
            long sessionId,
            Long turnId,
            String kind,
            int attempts,
            String token
    ) {}

    public Job claim() {
        var candidate = jobs.findEligibleForUpdate();
        if (candidate.isEmpty()) return null;
        var job = candidate.get();
        int attempt = job.getAttempts() + 1;
        String token = UUID.randomUUID().toString();
        if ("RUNNING".equals(job.getStatus())) jobs.expireAttempts(job.getId());
        jobs.acquireLease(job.getId(), token);
        jobs.recordAttempt(job.getId(), attempt, token);
        return new Job(job.getId(), job.getSessionId(), job.getTurnId(), job.getKind(), attempt, token);
    }

    private boolean current(Job j) {
        // Every mutation locks session before job, including /end and /retry.
        sessions.lockById(j.sessionId()).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
        return jobs.findCurrentForUpdate(j.id(), j.token()).isPresent();
    }

    public boolean exhausted(Job j) {
        return j.attempts() > jobs.maxAttempts(j.id());
    }

    public SpeakingSession session(Long id) {
        return sessions.findById(id).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
    }

    public SpeakingTurn turn(Long id) {
        return turns.findById(id).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
    }

    public boolean progress(Job j, String text) {
        if (!current(j)) {
            return false;
        }
        turn(j.turnId()).setTranscriptText(text);
        return true;
    }

    public void inputDone(Job j, String transcript, String metrics) {
        if (!current(j)) {
            return;
        }
        SpeakingSession s = sessions.lockById(j.sessionId()).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
        SpeakingTurn t = turn(j.turnId());
        t.setTranscriptText(transcript);
        t.setAudioMetricsJson(metrics);
        JsonNode metricNode = json.read(metrics);
        t.setDurationSeconds(metricNode.has("durationSeconds") ? metricNode.path("durationSeconds").asDouble() : null);
        t.setMetricsVersion(metricNode.path("metricsVersion").asText("1"));
        t.setAudioAnalysisStatus(metricNode.path("audioAnalysisStatus").asText(
                metricNode.has("durationSeconds") ? "MEASURED" : "INSUFFICIENT_DATA"));
        t.setStatus("COMPLETED");

        // A turn accepted just before the learner ended the session is still graded, but nobody will hear a reply.
        if (!ended(s)) {
            SpeakingTurn reply = turns.saveAndFlush(SpeakingTurn.builder()
                    .session(s)
                    .turnIndex(t.getTurnIndex() + 1)
                    .speaker(SpeakerRole.AI)
                    .transcriptText("")
                    .evaluationStatus("NOT_APPLICABLE")
                    .build());
            enqueue(j.sessionId(), reply.getId(), "RESPONSE");
        }
        enqueue(j.sessionId(), t.getId(), "TURN_EVALUATION");
        done(j);
    }

    public boolean textReady(Job j, String text) {
        if (!current(j)) {
            return false;
        }
        SpeakingTurn t = turn(j.turnId());
        t.setTranscriptText(text);
        t.setResponseTextReady(true);
        return true;
    }

    public void reportBlocked(Job j) {
        if (!current(j)) {
            return;
        }
        jobs.blockReport(j.id());
        finishAttempt(j, "FAILED", "TURN_PROCESSING_FAILED", "A required turn failed", true);
        sessions.lockById(j.sessionId()).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException).setStatus("EVALUATION_FAILED");
    }

    /** A new reading of the reply starts: sentences a failed attempt left behind are dropped. */
    public void clearSegments(Job j) {
        if (current(j)) {
            segments.deleteByTurnId(j.turnId());
        }
    }

    /** Stores one read sentence of the reply; false when the job lost its lease (stop reading). */
    public boolean segmentReady(Job j, int index, byte[] audio) {
        if (!current(j)) {
            return false;
        }
        segments.upsert(j.turnId(), index, audio);
        return true;
    }

    /** The reply's sentences joined in order: one MP3 for the turn, as when it is read in one go. */
    @Transactional(readOnly = true)
    public byte[] joinedSegments(Long turnId) {
        var out = new ByteArrayOutputStream();
        for (byte[] part : segments.findAudioInOrder(turnId)) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    /** How many sentences of each turn of the session are ready (turn id → count). */
    @Transactional(readOnly = true)
    public Map<Long, Integer> segmentCounts(Long sessionId) {
        Map<Long, Integer> counts = new LinkedHashMap<>();
        for (var ref : segments.findRefsBySessionId(sessionId)) {
            counts.merge(ref.getTurnId(), 1, Integer::sum);
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public boolean isAiTurnOf(Long sessionId, Long turnId) {
        return turns.existsByIdAndSession_IdAndSpeaker(turnId, sessionId, SpeakerRole.AI);
    }

    @Transactional(readOnly = true)
    public byte[] segmentAudio(Long turnId, int index) {
        return segments.findAudio(turnId, index).orElseThrow(ErrorCode.SPEAKING_AUDIO_MISSING::toException);
    }

    public void responseDone(Job j, String text, byte[] audio) {
        responseDone(j, text, audio, null);
    }

    public void responseDone(Job j, String text, byte[] audio, String audioUrl) {
        if (!current(j)) {
            return;
        }
        SpeakingTurn t = turn(j.turnId());
        t.setTranscriptText(text);
        t.setAudioData(audio);
        t.setAudioUrl(audioUrl);
        t.setAudioContentType("audio/mpeg");
        t.setAudioStatus("READY");
        t.setStatus("COMPLETED");
        t.setErrorCode(null);
        done(j);
    }

    public void evaluationDone(Job j, JsonNode evaluation) {
        if (!current(j)) {
            return;
        }
        SpeakingTurn t = turn(j.turnId());
        t.setGrammarErrorsJson(json.encode(evaluation.path("grammar_errors")));
        t.setVocabularySuggestionsJson(json.encode(evaluation.path("vocabulary_suggestions")));
        t.setEvaluationStatus("COMPLETED");
        t.setErrorCode(null);
        done(j);
    }

    public void reportDone(Job j, JsonNode report, Short fluency, Short intonation) {
        if (!current(j)) {
            return;
        }
        SpeakingSession s = sessions.lockById(j.sessionId()).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException);
        if ("COMPLETED".equals(s.getStatus())) {
            done(j);
            return;
        }

        s.setEvaluationJson(json.encode(report));
        s.setFluencyScore(fluency);
        s.setIntonationScore(intonation);
        s.setTaskCompletionScore((short) report.path("task_completion_score").asInt());

        // Learner-created scenarios can be made trivially easy, so they earn a flat, lower reward.
        boolean custom = json.read(s.getScenarioSnapshotJson()).path("custom").asBoolean(false);
        short xp = systemSettings.get(SpeakingXpConfig.class).xpFor(custom, s.getHintUsedCount());
        boolean rewarded = rewards.insertOnce(s.getId(), s.getStudent().getId(), xp) > 0;
        if (rewarded) {
            // Through the ledger so the per-day XP behind the weekly leaderboard and leagues includes speaking.
            xpLedger.award(s.getStudent().getId(), xp);
            // A completed speaking session is a learning day, like mini-games and vocabulary reviews.
            stats.recordActivityDay(s.getStudent().getId(), LocalDate.now(AppTimeZone.ZONE));
        }

        // A repeated report keeps what was awarded the first time, even if the admin changed the amounts since.
        s.setXpEarned(rewarded || s.getXpEarned() == null ? Short.valueOf(xp) : s.getXpEarned());
        s.setStatus("COMPLETED");
        learningActivityEvents.speakingSessionEvaluated(s);
        done(j);
    }

    public void defer(Job j) {
        if (current(j)) {
            jobs.defer(j.id());
            finishAttempt(j, "DEFERRED", null, null, true);
        }
    }

    public void failed(Job j, Exception failure) {
        if (!current(j)) {
            return;
        }
        int limit = jobs.maxAttempts(j.id());
        boolean noSpeech = failure instanceof AppException app
                && app.getErrorCode() == ErrorCode.SPEAKING_AUDIO_NO_SPEECH;
        if (noSpeech && "INPUT".equals(j.kind()) && j.turnId() != null) {
            skipSilentTurn(j);
            return;
        }
        boolean terminal = noSpeech || j.attempts() >= limit;
        String code = failure instanceof AppException app
                ? app.getErrorCode().name()
                : failure instanceof IllegalArgumentException ? "INVALID_AI_OUTPUT" : "PROVIDER_OR_PROCESSING_ERROR";
        // Exception messages may contain provider payloads or credentials. Store only the class.
        String message = failure.getClass().getSimpleName();
        int delay = Math.min(300, 10 * (1 << Math.min(j.attempts() - 1, 5)));
        jobs.updateFailure(j.id(), terminal ? "FAILED" : "PENDING", terminal, code, message, delay);
        finishAttempt(j, "FAILED", code, message, !terminal);
        if (terminal) {
            if (j.turnId() == null) {
                sessions.lockById(j.sessionId()).orElseThrow(ErrorCode.SESSION_NOT_FOUND::toException).setStatus("EVALUATION_FAILED");
            } else {
                SpeakingTurn t = turn(j.turnId());
                t.setErrorCode(code);
                if ("INPUT".equals(j.kind())) {
                    t.setAudioAnalysisStatus("FAILED");
                } else if ("RESPONSE".equals(j.kind())) {
                    t.setAudioStatus("FAILED");
                    t.setStatus("FAILED");
                    t.setAudioErrorCode(code);
                }
                if ("TURN_EVALUATION".equals(j.kind())) {
                    t.setEvaluationStatus("FAILED");
                } else {
                    t.setStatus("FAILED");
                }
            }
        }
    }

    /**
     * A recording without speech is not a processing failure: the turn is set aside (SKIPPED) so the learner can
     * speak again and the session can still be evaluated. The job is closed, not failed, so a session retry does not
     * transcribe the same silence again.
     */
    private void skipSilentTurn(Job j) {
        SpeakingTurn t = turn(j.turnId());
        t.setStatus(SKIPPED);
        t.setErrorCode(ErrorCode.SPEAKING_AUDIO_NO_SPEECH.name());
        t.setTranscriptText("");
        t.setAudioAnalysisStatus("INSUFFICIENT_DATA");
        t.setEvaluationStatus("NOT_APPLICABLE");
        jobs.complete(j.id());
        finishAttempt(j, "FAILED", ErrorCode.SPEAKING_AUDIO_NO_SPEECH.name(), "NoSpeech", false);
    }

    private void done(Job j) {
        jobs.complete(j.id());
        finishAttempt(j, "SUCCEEDED", null, null, false);
    }

    private void finishAttempt(Job j, String status, String code, String message, boolean retryable) {
        jobs.finishAttempt(j.id(), j.token(), status, code, message, retryable);
    }

}
