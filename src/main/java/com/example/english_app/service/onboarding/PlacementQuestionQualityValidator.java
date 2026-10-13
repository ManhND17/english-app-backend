package com.example.english_app.service.onboarding;

import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Publication gate for placement content and its long-lived listening media. */
@Component
@RequiredArgsConstructor
public class PlacementQuestionQualityValidator {

    public static final String APPROVED_PENDING_AUDIO = "APPROVED_PENDING_AUDIO";

    private static final Set<String> ALLOWED_VOICES = Set.of(
            "en-US-AriaNeural",
            "en-US-GuyNeural");

    private final ObjectMapper objectMapper;

    public void validateForActivation(Question question) {
        JsonNode root = parse(question);
        validateCommon(question, root);
        switch (question.getQuestionType()) {
            case MULTIPLE_CHOICE -> validateMultipleChoice(question, root);
            case FILL_BLANK -> validateFillBlank(question, root);
            case READING_COMPREHENSION -> validateReading(question, root);
            case LISTENING -> {
                validateListeningContent(question, root);
                if (!isTrustedAudioUrl(question.getPlacementAudioUrl())) {
                    reject("Listening question must use a pre-generated HTTPS audio URL");
                }
            }
            case PRONUNCIATION -> validatePronunciation(question, root);
        }
    }

    public ListeningPrompt validateListeningContent(Question question) {
        JsonNode root = parse(question);
        validateCommon(question, root);
        validateListeningContent(question, root);
        String voice = text(root, "voice");
        if (voice == null) {
            voice = question.getId() != null && question.getId() % 2 == 0
                    ? "en-US-AriaNeural"
                    : "en-US-GuyNeural";
        }
        if (!ALLOWED_VOICES.contains(voice)) {
            reject("Listening voice is not supported: " + voice);
        }
        return new ListeningPrompt(text(root, "transcript"), voice);
    }

    public boolean isApprovedPendingAudio(Question question) {
        try {
            JsonNode root = parse(question);
            return APPROVED_PENDING_AUDIO.equals(text(root, "publicationStatus"));
        } catch (AppException ignored) {
            return false;
        }
    }

    public boolean isTrustedAudioUrl(String value) {
        if (value == null || value.isBlank()) return false;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!normalized.startsWith("https://")
                || normalized.contains("soundhelix.com")
                || normalized.contains("example.com")
                || normalized.contains("localhost")
                || normalized.contains("/tts/stream")) {
            return false;
        }
        try {
            URI uri = URI.create(value.trim());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public void markMediaPublished(Question question) {
        JsonNode parsed = parse(question);
        if (!(parsed instanceof ObjectNode root)) {
            reject("contentJson must be a JSON object");
            return;
        }
        root.put("publicationStatus", "PUBLISHED");
        try {
            question.setContentJson(objectMapper.writeValueAsString(root));
        } catch (Exception exception) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Could not update placement media publication status");
        }
    }

    private void validateCommon(Question question, JsonNode root) {
        if (question.getQuestionType() == null || question.getCefrLevel() == null || question.getSkill() == null) {
            reject("Question type, skill and CEFR level are required");
        }
        if (question.getCorrectAnswer() == null || question.getCorrectAnswer().isBlank()) {
            reject("Correct answer is required");
        }
        if (!root.isObject()) {
            reject("contentJson must be a JSON object");
        }
    }

    private void validateMultipleChoice(Question question, JsonNode root) {
        String prompt = requiredText(root, "question");
        String lower = prompt.toLowerCase(Locale.ROOT);
        if (lower.startsWith("choose the best word:") || lower.startsWith("choose the correct grammar:")) {
            reject("Placeholder placement prompt cannot be published");
        }
        if (prompt.length() < 12) {
            reject("Placement prompt is too short to provide meaningful context");
        }
        validateFourOptions(question, root);
    }

    private void validateFillBlank(Question question, JsonNode root) {
        String prompt = requiredText(root, "question");
        if (!prompt.contains("___") || prompt.length() < 12) {
            reject("Fill-blank question must contain a contextual blank");
        }
        if (root.has("options")) validateFourOptions(question, root);
    }

    private void validateReading(Question question, JsonNode root) {
        String passage = requiredText(root, "passage");
        if (passage.toLowerCase(Locale.ROOT).startsWith("this is a passage for level")) {
            reject("Placeholder reading passage cannot be published");
        }
        int minimumWords = switch (question.getCefrLevel()) {
            case A1 -> 12;
            case A2 -> 18;
            case B1 -> 28;
            case B2 -> 40;
            case C1 -> 55;
            case C2 -> 70;
        };
        if (wordCount(passage) < minimumWords) {
            reject("Reading passage is too short for " + question.getCefrLevel());
        }
        if (requiredText(root, "question").length() < 12) {
            reject("Reading question is too short");
        }
        validateFourOptions(question, root);
    }

    private void validateListeningContent(Question question, JsonNode root) {
        if (question.getQuestionType() != QuestionType.LISTENING) {
            reject("Only listening questions can generate placement listening media");
        }
        String transcript = requiredText(root, "transcript");
        String prompt = requiredText(root, "question");
        if (prompt.toLowerCase(Locale.ROOT).startsWith("what did you hear about")) {
            reject("Placeholder listening prompt cannot be published");
        }
        int minimumWords = switch (question.getCefrLevel()) {
            case A1 -> 6;
            case A2 -> 10;
            case B1 -> 18;
            case B2 -> 28;
            case C1 -> 40;
            case C2 -> 55;
        };
        if (wordCount(transcript) < minimumWords) {
            reject("Listening transcript is too short for " + question.getCefrLevel());
        }
        if (prompt.length() < 12) {
            reject("Listening question is too short");
        }
        validateFourOptions(question, root);
    }

    private void validatePronunciation(Question question, JsonNode root) {
        String word = requiredText(root, "word");
        String referenceText = requiredText(root, "referenceText");
        String ipa = requiredText(root, "ipaTranscription");
        requiredText(root, "assessmentFocus");
        if (!referenceText.equalsIgnoreCase(question.getCorrectAnswer().trim())
                || !word.equals(referenceText)) {
            reject("Pronunciation answer, word and referenceText must match");
        }
        if (!ipa.startsWith("/") || !ipa.endsWith("/") || ipa.length() < 3) {
            reject("Pronunciation question must contain a slash-delimited IPA transcription");
        }
        String normalizedIpa = ipa.substring(1, ipa.length() - 1)
                .replaceAll("[^\\p{L}]", "")
                .toLowerCase(Locale.ROOT);
        String normalizedWord = word.replaceAll("[^\\p{L}]", "").toLowerCase(Locale.ROOT);
        if (normalizedIpa.equals(normalizedWord)) {
            reject("Pronunciation IPA cannot be the word wrapped in slashes");
        }

        int words = wordCount(referenceText);
        int minimumWords = switch (question.getCefrLevel()) {
            case A1 -> 3;
            case A2 -> 4;
            case B1 -> 6;
            case B2 -> 8;
            case C1 -> 6;
            case C2 -> 7;
        };
        if (words < minimumWords) {
            reject("Pronunciation reference text is too short for " + question.getCefrLevel());
        }
    }

    private void validateFourOptions(Question question, JsonNode root) {
        JsonNode options = root.get("options");
        if (options == null || !options.isArray() || options.size() != 4) {
            reject("Published placement questions must contain exactly four options");
        }
        Set<String> unique = new HashSet<>();
        boolean answerFound = false;
        for (JsonNode option : options) {
            String value = option.asText().trim();
            if (value.isBlank() || !unique.add(value.toLowerCase(Locale.ROOT))) {
                reject("Placement options must be non-blank and unique");
            }
            if (value.equalsIgnoreCase(question.getCorrectAnswer().trim())) answerFound = true;
        }
        if (!answerFound) {
            reject("Correct answer must match one of the four options");
        }
    }

    private JsonNode parse(Question question) {
        try {
            JsonNode root = objectMapper.readTree(question.getContentJson());
            if (root == null) throw new IllegalArgumentException("empty JSON");
            return root;
        } catch (Exception exception) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Invalid placement content JSON");
        }
    }

    private String requiredText(JsonNode root, String field) {
        String value = text(root, field);
        if (value == null) reject("Placement content is missing " + field);
        return value;
    }

    private String text(JsonNode root, String field) {
        JsonNode value = root == null ? null : root.get(field);
        if (value == null || value.isNull() || !value.isTextual() || value.asText().isBlank()) return null;
        return value.asText().trim();
    }

    private int wordCount(String value) {
        return value.trim().split("\\s+").length;
    }

    private void reject(String message) {
        throw new AppException(ErrorCode.INVALID_REQUEST, message);
    }

    public record ListeningPrompt(String transcript, String voice) {
    }
}
