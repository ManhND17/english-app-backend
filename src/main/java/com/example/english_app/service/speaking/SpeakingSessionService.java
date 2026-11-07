package com.example.english_app.service.speaking;

import com.example.english_app.dto.request.StartSessionRequest;
import com.example.english_app.dto.response.AudioInputResponse;
import com.example.english_app.dto.response.SessionEvaluationResponse;
import com.example.english_app.dto.response.SpeakingSessionResponse;
import com.example.english_app.dto.response.SpeakingTurnResponse;
import com.example.english_app.dto.response.SpeakingReportSummaryResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.SpeakingMapper;
import com.example.english_app.repository.speaking.SpeakingTurnSummary;
import com.example.english_app.entity.user.User;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.subscription.AiPlanLimits;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.data.domain.Pageable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SpeakingSessionService {

    private final SpeakingStore store;
    private final SpeakingAccess access;
    private final SpeakingMapper mapper;
    private final SpeakingJson json;
    private final CloudinaryService cloudinary;
    private final AiPlanLimits planLimits;

    @org.springframework.beans.factory.annotation.Value("${speaking.segmented-audio:false}")
    private boolean segmentedAudio;

    @Transactional
    public SpeakingSessionResponse startSession(StartSessionRequest request, String requestKey) {
        validateKey(requestKey);
        User user = access.user();
        SpeakingSession session = store.start(user.getId(), request.getScenarioId(), requestKey,
                planLimits.of(user).customSessionTurnLimit());
        List<SpeakingTurn> history = store.historyWithoutAudio(session.getId());
        SpeakingSessionResponse response = mapper.toSessionResponse(session, history);
        if (!history.isEmpty()) {
            response.setGreetingTurnId(history.getFirst().getId());
        }
        return response;
    }

    public AudioInputResponse processUserAudio(Long id, String requestKey, MultipartFile file) {
        validateKey(requestKey);
        Long userId = access.userId();
        store.owned(id, userId);

        if (file == null || file.isEmpty()) {
            throw ErrorCode.AUDIO_EMPTY_OR_CORRUPT.toException();
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw ErrorCode.AUDIO_PAYLOAD_TOO_LARGE.toException();
        }

        try {
            byte[] data = file.getBytes();
            String mime = AudioMetricsService.detectMime(data);
            String inputHash = hash(data);
            SpeakingTurn turn = store.submit(id, userId, requestKey, inputHash, data, mime, null);
            if (turn.getAudioUrl() == null || turn.getAudioUrl().isBlank()) {
                try {
                    String audioUrl = cloudinary.uploadFile(data, "video",
                            "speaking/session-" + id + "/student-" + requestKey);
                    store.attachAudioUrl(id, userId, turn.getId(), audioUrl);
                } catch (RuntimeException uploadFailure) {
                    // The DB copy remains the canonical fallback; worker can process it without Cloudinary.
                    log.warn("Speaking input audio upload failed sessionId={} turnId={} error={}",
                            id, turn.getId(), uploadFailure.getClass().getSimpleName());
                }
            }
            return new AudioInputResponse(turn.getId(), turn.getStatus(), turn.getTranscriptText());
        } catch (IOException e) {
            throw ErrorCode.AUDIO_PROCESSING_FAILED.toException();
        }
    }

    public AudioInputResponse processText(Long id, String requestKey, String text) {
        validateKey(requestKey);
        if (text == null || text.isBlank() || text.length() > 4000) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        String sanitizedText = text.strip();
        SpeakingTurn turn = store.submit(
                id,
                access.userId(),
                requestKey,
                hash(sanitizedText.getBytes(StandardCharsets.UTF_8)),
                null,
                null,
                sanitizedText
        );
        return new AudioInputResponse(turn.getId(), turn.getStatus(), turn.getTranscriptText());
    }

    @Transactional
    public SessionEvaluationResponse endSession(Long id) {
        Long userId = access.userId();
        store.end(id, userId);
        return reportFor(id, userId);
    }

    @Transactional(readOnly = true)
    public SessionEvaluationResponse report(Long id) {
        return reportFor(id, access.userId());
    }

    @Transactional(readOnly = true)
    public SessionEvaluationResponse reportFor(Long id, Long userId) {
        return streamingSnapshot(id, userId).report();
    }

    @Transactional(readOnly = true)
    public void checkOwnership(Long id, Long userId) {
        store.owned(id, userId);
    }

    /** {@code audioSegments}: read sentences of each AI turn (turn id → count), when speaking.segmented-audio is on. */
    public record StreamingSnapshot(SessionEvaluationResponse report, Set<Long> finalizedAiTurnIds,
            Map<Long, Integer> audioSegments) {
        public StreamingSnapshot(SessionEvaluationResponse report, Set<Long> finalizedAiTurnIds) {
            this(report, finalizedAiTurnIds, Map.of());
        }
    }

    @Transactional(readOnly = true)
    public StreamingSnapshot streamingSnapshot(Long id, Long userId) {
        SpeakingSession session = store.owned(id, userId);
        List<SpeakingTurnSummary> history = store.historySummaries(id);
        List<SpeakingTurnResponse> turns = history.stream()
                .map(turn -> turnResponse(id, turn))
                .toList();

        var report = SessionEvaluationResponse.builder()
                .sessionId(id)
                .studentTurnLimit(store.studentTurnLimit(session))
                .status(session.getStatus())
                .fluencyScore(session.getFluencyScore())
                .intonationScore(session.getIntonationScore())
                .taskCompletionScore(session.getTaskCompletionScore())
                .xpEarned(session.getXpEarned())
                .hintUsedCount(session.getHintUsedCount())
                .evaluation(json.read(session.getEvaluationJson()))
                .turns(turns)
                .build();
        var finalizedIds = history.stream()
                .filter(t -> t.speaker() == SpeakerRole.AI
                        && (t.responseTextReady() || "COMPLETED".equals(t.status())))
                .map(SpeakingTurnSummary::id).collect(Collectors.toSet());
        return new StreamingSnapshot(report, finalizedIds, segmentedAudio ? store.segmentCounts(id) : Map.of());
    }

    /** One read sentence of an AI turn's reply (MP3), for the app to play before the whole reply is read. */
    @Transactional(readOnly = true)
    public byte[] audioSegment(Long id, Long turnId, int index) {
        store.owned(id, access.userId());
        // Checked without loading the turn: its row carries the whole reply's audio.
        if (!store.isAiTurnOf(id, turnId)) {
            throw ErrorCode.SESSION_NOT_FOUND.toException();
        }
        return store.segmentAudio(turnId, index);
    }

    private SpeakingTurnResponse turnResponse(Long sessionId, SpeakingTurnSummary turn) {
        SpeakingTurnResponse response = mapper.toTurnResponse(turn.toTurn());
        if (turn.hasStoredAudio() && (turn.audioUrl() == null || turn.audioUrl().isBlank())) {
            response.setAudioUrl("/api/v1/speaking-session/" + sessionId + "/turns/" + turn.id() + "/audio");
        }
        return response;
    }

    @Transactional(readOnly = true)
    public SpeakingTurn audio(Long id, Long turnId) {
        store.owned(id, access.userId());
        SpeakingTurn turn = store.turn(turnId);
        if (!turn.getSession().getId().equals(id)) {
            throw ErrorCode.SESSION_NOT_FOUND.toException();
        }
        if (turn.getSpeaker() == SpeakerRole.AI) {
            if ("FAILED".equals(turn.getAudioStatus()) || "FAILED".equals(turn.getStatus())) {
                throw ErrorCode.SPEAKING_AUDIO_FAILED.toException();
            }
            if (!"READY".equals(turn.getAudioStatus())) throw ErrorCode.SPEAKING_AUDIO_PENDING.toException();
        }
        if (turn.getAudioData() == null || turn.getAudioData().length == 0) {
            throw ErrorCode.SPEAKING_AUDIO_MISSING.toException();
        }
        return turn;
    }

    @Transactional(readOnly = true)
    public SessionEvaluationResponse recover(String startKey) {
        validateKey(startKey);
        Long userId = access.userId();
        return reportFor(store.recover(userId, startKey).getId(), userId);
    }

    @Transactional(readOnly = true)
    public List<SpeakingSessionResponse> activeSessions() {
        return store.activeSessions(access.userId()).stream()
                .map(s -> mapper.toSessionResponse(s, store.historyWithoutAudio(s.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<SpeakingReportSummaryResponse> reports(Pageable pageable) {
        return PageResponse.of(store.reports(access.userId(), pageable).map(mapper::toReportSummary));
    }


    public JsonNode hint(Long id, String key) {
        validateKey(key);
        return store.hint(id, access.userId(), key);
    }

    public void retry(Long id) {
        store.retry(id, access.userId());
    }

    public void retryTurn(Long id, Long turnId) {
        store.retry(id, access.userId(), turnId);
    }

    private void validateKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9_-]{8,100}")) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
    }

    private String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not found", e);
        }
    }
}
