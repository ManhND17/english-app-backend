package com.example.english_app.mapper;

import com.example.english_app.dto.response.GrammarCorrection;
import com.example.english_app.dto.response.VocabularySuggestion;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.stream.StreamSupport;

import com.example.english_app.dto.response.SpeakingScenarioResponse;
import com.example.english_app.dto.response.SpeakingSessionResponse;
import com.example.english_app.dto.response.SpeakingReportSummaryResponse;
import com.example.english_app.dto.response.SpeakingTurnResponse;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;
import com.example.english_app.entity.enums.ContentScope;

@Slf4j
@Component
@RequiredArgsConstructor
public class SpeakingMapper {

    private final ObjectMapper objectMapper;

    public SpeakingScenarioResponse toScenarioResponse(SpeakingScenario entity) {
        if (entity == null) return null;

        Object hintPhrases = parseJson(entity.getHintPhrasesJson());

        return SpeakingScenarioResponse.builder()
                .id(entity.getId())
                .titleVi(entity.getTitleVi())
                .titleEn(entity.getTitleEn())
                .contextDescription(entity.getContextDescription())
                .aiRoleName(entity.getAiRoleName())
                .aiRoleAvatarUrl(entity.getAiRoleAvatarUrl())
                .aiSystemPrompt(entity.getAiSystemPrompt())
                .goalDescription(entity.getGoalDescription())
                .hintPhrases(hintPhrases)
                .cefrLevel(entity.getCefrLevel())
                .topicId(entity.getTopic() != null ? entity.getTopic().getId() : null)
                .isActive(entity.getIsActive())
                .contentScope(entity.getContentScope())
                .createdById(entity.getCreatedById())
                .reviewStatus(entity.getReviewStatus())
                .reviewNote(entity.getReviewNote())
                .build();
    }

    public SpeakingSessionResponse toSessionResponse(SpeakingSession entity, List<SpeakingTurn> turns) {
        if (entity == null) return null;

        Object evaluation = parseJson(entity.getEvaluationJson());
        
        List<SpeakingTurnResponse> turnResponses = null;
        if (turns != null) {
            turnResponses = turns.stream()
                    .map(this::toTurnResponse)
                    .collect(Collectors.toList());
        }

        return SpeakingSessionResponse.builder()
                .id(entity.getId())
                .status(entity.getStatus())
                .studentId(entity.getStudent() != null ? entity.getStudent().getId() : null)
                .scenarioId(entity.getScenario() != null ? entity.getScenario().getId() : null)
                .startedAt(entity.getStartedAt())
                .endedAt(entity.getEndedAt())
                .hintUsedCount(entity.getHintUsedCount())
                .taskCompletionScore(entity.getTaskCompletionScore())
                .fluencyScore(entity.getFluencyScore())
                .intonationScore(entity.getIntonationScore())
                .xpEarned(entity.getXpEarned())
                .studentTurnLimit(studentTurnLimit(entity.getScenarioSnapshotJson()))
                .evaluation(evaluation)
                .turns(turnResponses)
                .build();
    }

    public SpeakingReportSummaryResponse toReportSummary(SpeakingSession entity) {
        if (entity == null) return null;

        SpeakingScenario scenario = entity.getScenario();
        return SpeakingReportSummaryResponse.builder()
                .sessionId(entity.getId())
                .status(entity.getStatus())
                .scenarioId(scenario != null ? scenario.getId() : null)
                .scenarioTitleVi(scenario != null ? scenario.getTitleVi() : null)
                .scenarioTitleEn(scenario != null ? scenario.getTitleEn() : null)
                .cefrLevel(scenario != null ? scenario.getCefrLevel() : null)
                .startedAt(entity.getStartedAt())
                .endedAt(entity.getEndedAt())
                .hintUsedCount(entity.getHintUsedCount())
                .taskCompletionScore(entity.getTaskCompletionScore())
                .fluencyScore(entity.getFluencyScore())
                .intonationScore(entity.getIntonationScore())
                .xpEarned(entity.getXpEarned())
                .build();
    }

    public SpeakingTurnResponse toTurnResponse(SpeakingTurn entity) {
        if (entity == null) return null;

        var grammarErrors = parseCorrectionArray(entity.getGrammarErrorsJson());
        var vocabularySuggestions = parseCorrectionArray(entity.getVocabularySuggestionsJson());

        return SpeakingTurnResponse.builder()
                .id(entity.getId())
                .turnIndex(entity.getTurnIndex())
                .status(entity.getStatus())
                .evaluationStatus(entity.getEvaluationStatus())
                .audioErrorCode(entity.getAudioErrorCode())
                .errorCode(entity.getErrorCode())
                .audioMetrics(parseJson(entity.getAudioMetricsJson()))
                .audioStatus(entity.getAudioStatus())
                .audioAnalysisStatus(entity.getAudioAnalysisStatus())
                .durationSeconds(entity.getDurationSeconds())
                .speaker(entity.getSpeaker())
                .transcriptText(entity.getTranscriptText())
                .audioUrl(entity.getAudioUrl())
                .grammarErrors(grammarErrors.stream().map(n -> new GrammarCorrection(
                        n.path("original").asText(n.path("error").asText("")), n.path("correction").asText(""), n.path("explanation").asText(""))).toList())
                .vocabularySuggestions(vocabularySuggestions.stream().map(n -> new VocabularySuggestion(
                        n.path("original").asText(n.path("word").asText("")), n.path("suggestion").asText(""), n.path("reason").asText(""))).toList())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private Integer studentTurnLimit(String snapshotJson) {
        if (snapshotJson == null || snapshotJson.isBlank()) return null;
        try {
            JsonNode limit = objectMapper.readTree(snapshotJson).path("studentTurnLimit");
            return limit.isIntegralNumber() ? limit.intValue() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private Object parseJson(String jsonString) {
        if (jsonString == null || jsonString.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(jsonString);
            if (node.isNull()) return null;
            if (node.isObject() || node.isArray()) {
                return objectMapper.convertValue(node, Object.class);
            }
        } catch (Exception e) {
            log.warn("Failed to parse legacy speaking JSON");
            return jsonString;
        }
        log.warn("Failed to parse legacy speaking JSON");
        return jsonString; // Preserve legacy scalar/malformed JSON fallback.
    }

    private List<JsonNode> parseCorrectionArray(String value) {
        if (value == null || value.isBlank()) return List.of();
        try {
            var node = objectMapper.readTree(value);
            if (!node.isArray()) throw new IllegalArgumentException("Expected correction array");
            return StreamSupport.stream(node.spliterator(), false).toList();
        } catch (Exception e) {
            log.warn("Cannot parse legacy speaking corrections");
            return List.of();
        }
    }
}
