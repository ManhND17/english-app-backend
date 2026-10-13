package com.example.english_app.service.onboarding;

import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/** Builds a strict learner-facing content contract and prevents internal answer/media data leaks. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlacementQuestionContentMapper {

    private final ObjectMapper objectMapper;

    public Map<String, Object> toLearnerContent(Question question) {
        return toLearnerContent(question, null);
    }

    /**
     * Builds learner content with a deterministic option order for one test session.
     * Retries see the same order, while different sessions cannot exploit the order
     * in which answers happen to be stored in the question bank.
     */
    public Map<String, Object> toLearnerContent(Question question, Long sessionId) {
        final JsonNode root;
        try {
            root = objectMapper.readTree(question.getContentJson());
        } catch (Exception exception) {
            log.error("Invalid placement content JSON for question {}", question.getId(), exception);
            throw ErrorCode.SYSTEM_ERROR.toException();
        }

        Map<String, Object> content = new LinkedHashMap<>();
        switch (question.getQuestionType()) {
            case MULTIPLE_CHOICE -> {
                copyRequired(root, content, "question", question);
                copyShuffledOptions(root, content, question, sessionId);
            }
            case FILL_BLANK -> {
                copyRequired(root, content, "question", question);
                if (root.hasNonNull("options")) {
                    copyShuffledOptions(root, content, question, sessionId);
                }
            }
            case READING_COMPREHENSION -> {
                copyRequiredAlias(root, content, "passage", "text", question);
                copyRequired(root, content, "question", question);
                copyShuffledOptions(root, content, question, sessionId);
            }
            case LISTENING -> {
                if (question.getPlacementAudioUrl() == null || question.getPlacementAudioUrl().isBlank()) {
                    log.error("Listening question {} has no pre-generated placement audio", question.getId());
                    throw ErrorCode.PLACEMENT_QUESTION_EXHAUSTED.toException();
                }
                content.put("audioUrl", question.getPlacementAudioUrl());
                copyRequired(root, content, "question", question);
                copyShuffledOptions(root, content, question, sessionId);
            }
            case PRONUNCIATION -> {
                copyRequired(root, content, "word", question);
                copyRequiredAlias(root, content, "referenceText", "word", question);
                copyRequiredAlias(root, content, "ipaTranscription", "ipa", question);
                if (root.hasNonNull("instruction")) {
                    copyOptional(root, content, "instruction");
                } else {
                    content.put("instruction", "Đọc to nội dung bên dưới vào microphone");
                }
                copyOptional(root, content, "audioGuideUrl");
            }
        }
        return content;
    }

    private void copyShuffledOptions(
            JsonNode root,
            Map<String, Object> target,
            Question question,
            Long sessionId) {
        JsonNode source = root.get("options");
        if (source == null || !source.isArray()) {
            invalidContent(question, "options");
        }

        List<String> options = new ArrayList<>();
        source.forEach(option -> options.add(option.asText()));
        SplittableRandom random = new SplittableRandom(optionSeed(question.getId(), sessionId));
        for (int i = options.size() - 1; i > 0; i--) {
            Collections.swap(options, i, random.nextInt(i + 1));
        }
        target.put("options", options);
    }

    private long optionSeed(Long questionId, Long sessionId) {
        long questionPart = questionId == null ? 0L : questionId;
        long sessionPart = sessionId == null ? 0L : sessionId;
        long value = questionPart * 0x9E3779B97F4A7C15L
                ^ Long.rotateLeft(sessionPart * 0xBF58476D1CE4E5B9L, 29);
        value ^= value >>> 30;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27;
        value *= 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private void copyRequired(JsonNode root, Map<String, Object> target, String field, Question question) {
        if (!root.hasNonNull(field)) {
            invalidContent(question, field);
        }
        target.put(field, objectMapper.convertValue(root.get(field), Object.class));
    }

    private void copyRequiredAlias(
            JsonNode root,
            Map<String, Object> target,
            String canonical,
            String legacy,
            Question question) {
        JsonNode value = root.hasNonNull(canonical) ? root.get(canonical) : root.get(legacy);
        if (value == null || value.isNull()) {
            invalidContent(question, canonical);
        }
        target.put(canonical, objectMapper.convertValue(value, Object.class));
    }

    private void copyOptional(JsonNode root, Map<String, Object> target, String field) {
        if (root.hasNonNull(field)) {
            target.put(field, objectMapper.convertValue(root.get(field), Object.class));
        }
    }

    private void invalidContent(Question question, String field) {
        log.error("Placement question {} ({}) is missing required field '{}'",
                question.getId(), question.getQuestionType(), field);
        throw ErrorCode.SYSTEM_ERROR.toException();
    }
}
