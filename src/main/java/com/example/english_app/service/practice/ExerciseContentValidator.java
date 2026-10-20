package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.ExerciseContentIssueResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ExerciseContentValidator {

    public enum Phase {
        DRAFT,
        PUBLISH
    }

    private static final Map<PracticeSkill, Set<ExerciseItemType>> ALLOWED_TYPES = Map.of(
            PracticeSkill.READING, Set.of(
                    ExerciseItemType.MULTIPLE_CHOICE,
                    ExerciseItemType.TRUE_FALSE_NG,
                    ExerciseItemType.FILL_BLANK,
                    ExerciseItemType.MATCHING),
            PracticeSkill.LISTENING, Set.of(
                    ExerciseItemType.MULTIPLE_CHOICE,
                    ExerciseItemType.TRUE_FALSE_NG,
                    ExerciseItemType.FILL_BLANK),
            PracticeSkill.GRAMMAR, Set.of(
                    ExerciseItemType.MULTIPLE_CHOICE,
                    ExerciseItemType.FILL_BLANK,
                    ExerciseItemType.ERROR_CORRECTION,
                    ExerciseItemType.ORDERING));

    private static final Map<CefrLevel, Integer> READING_TARGET_WORDS = readingTargets();
    private static final Pattern WORD_PATTERN = Pattern.compile("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*");
    private static final Pattern BLANK_PATTERN = Pattern.compile("___");
    private static final Pattern MATCH_PAIR_PATTERN = Pattern.compile("^([^\\s,\\-]+)-([^\\s,\\-]+)$");

    public ExerciseContentValidationResponse validate(
            SkillExercise exercise,
            List<SkillExerciseItem> items,
            Phase phase) {
        List<ExerciseContentIssueResponse> errors = new ArrayList<>();
        List<ExerciseContentIssueResponse> warnings = new ArrayList<>();

        validateExerciseShape(exercise, errors);
        validateItemCountAndPositions(items, errors);

        if (exercise != null && exercise.getSkill() != null) {
            validateSkillSpecificContent(exercise, errors, phase);
            validateItems(exercise.getSkill(), items, errors, warnings, phase);
        }

        return new ExerciseContentValidationResponse(
                errors.isEmpty(),
                List.copyOf(errors),
                List.copyOf(warnings));
    }

    private void validateExerciseShape(
            SkillExercise exercise,
            List<ExerciseContentIssueResponse> errors) {
        if (exercise == null) {
            errors.add(issue("EXERCISE_REQUIRED", "exercise", null, "Bài luyện không được để trống"));
            return;
        }
        if (exercise.getSkill() == null) {
            errors.add(issue("SKILL_REQUIRED", "skill", null, "Kỹ năng không được để trống"));
        }
        if (exercise.getCefrLevel() == null || exercise.getCefrLevel() == CefrLevel.C2) {
            errors.add(issue("CEFR_UNSUPPORTED", "cefrLevel", null,
                    "Bài luyện chỉ hỗ trợ CEFR từ A1 đến C1"));
        }
        if (isBlank(exercise.getTitle())) {
            errors.add(issue("TITLE_REQUIRED", "title", null, "Tiêu đề bài luyện không được để trống"));
        } else if (exercise.getTitle().length() > 200) {
            errors.add(issue("TITLE_TOO_LONG", "title", null, "Tiêu đề bài luyện tối đa 200 ký tự"));
        }
        if (exercise.getEstimatedMinutes() == null
                || exercise.getEstimatedMinutes() < 1
                || exercise.getEstimatedMinutes() > 30) {
            errors.add(issue("ESTIMATED_MINUTES", "estimatedMinutes", null,
                    "Thời gian dự kiến phải từ 1 đến 30 phút"));
        }
    }

    private void validateItemCountAndPositions(
            List<SkillExerciseItem> items,
            List<ExerciseContentIssueResponse> errors) {
        if (items == null || items.size() < 5 || items.size() > 8) {
            errors.add(issue("ITEM_COUNT", "items", null, "Bài luyện phải có từ 5 đến 8 câu hỏi"));
            return;
        }
        Set<Short> positions = new HashSet<>();
        for (SkillExerciseItem item : items) {
            if (item != null && item.getPosition() != null) {
                positions.add(item.getPosition());
            }
        }
        for (short position = 1; position <= items.size(); position++) {
            if (!positions.contains(position)) {
                errors.add(issue("ITEM_POSITIONS", "items.position", null,
                        "Vị trí câu hỏi phải liên tục từ 1 đến " + items.size()));
                return;
            }
        }
        if (positions.size() != items.size()) {
            errors.add(issue("ITEM_POSITIONS", "items.position", null,
                    "Vị trí câu hỏi không được trùng nhau"));
        }
    }

    private void validateSkillSpecificContent(
            SkillExercise exercise,
            List<ExerciseContentIssueResponse> errors,
            Phase phase) {
        PracticeSkill skill = exercise.getSkill();
        if (skill == PracticeSkill.GRAMMAR) {
            if (exercise.getGrammarPoint() == null || exercise.getTopic() != null) {
                errors.add(issue("GRAMMAR_TARGET", "grammarPointId", null,
                        "Bài Ngữ pháp phải có đúng một chủ điểm ngữ pháp và không có chủ đề"));
            }
            if (isBlank(exercise.getPassage())) {
                errors.add(issue("GRAMMAR_PASSAGE", "passage", null,
                        "Bài Ngữ pháp phải có phần tóm tắt quy tắc"));
            }
        } else {
            if (exercise.getTopic() == null || exercise.getGrammarPoint() != null) {
                errors.add(issue("TOPIC_TARGET", "topicId", null,
                        "Bài Đọc và Nghe phải có đúng một chủ đề và không có chủ điểm ngữ pháp"));
            }
        }

        if (skill == PracticeSkill.READING) {
            validateReadingPassage(exercise, errors);
        } else if (skill == PracticeSkill.LISTENING) {
            if (isBlank(exercise.getTranscript())) {
                errors.add(issue("LISTENING_TRANSCRIPT", "transcript", null,
                        "Bài Nghe phải có kịch bản"));
            } else {
                int words = countWords(exercise.getTranscript());
                if (words < 75 || words > 300) {
                    errors.add(issue("LISTENING_WORD_COUNT", "transcript", null,
                            "Kịch bản bài Nghe phải có 75–300 từ; hiện có " + words + " từ"));
                }
                if (!ListeningSsmlBuilder.isDialogueFormatValid(exercise.getTranscript())) {
                    errors.add(issue("LISTENING_DIALOGUE_FORMAT", "transcript", null,
                            "Nếu dùng hội thoại, mỗi dòng phải bắt đầu bằng A: hoặc B:"));
                }
            }
            if (phase == Phase.PUBLISH
                    && (isBlank(exercise.getAudioUrl())
                    || exercise.getAudioDurationSeconds() == null
                    || exercise.getAudioDurationSeconds() <= 0)) {
                errors.add(issue("LISTENING_AUDIO", "audioUrl", null,
                        "Bài Nghe phải có audio và thời lượng hợp lệ trước khi xuất bản"));
            } else if (phase == Phase.PUBLISH
                    && (exercise.getAudioDurationSeconds() < 30
                    || exercise.getAudioDurationSeconds() > 120)) {
                errors.add(issue("LISTENING_AUDIO_DURATION", "audioDurationSeconds", null,
                        "Audio bài Nghe phải dài từ 30 đến 120 giây"));
            }
        }
    }

    private void validateReadingPassage(
            SkillExercise exercise,
            List<ExerciseContentIssueResponse> errors) {
        if (isBlank(exercise.getPassage())) {
            errors.add(issue("READING_PASSAGE", "passage", null, "Bài Đọc phải có đoạn văn"));
            return;
        }
        Integer target = READING_TARGET_WORDS.get(exercise.getCefrLevel());
        if (target == null) {
            return;
        }
        int minimum = (int) Math.floor(target * 0.7d);
        int maximum = (int) Math.ceil(target * 1.3d);
        int actual = countWords(exercise.getPassage());
        if (actual < minimum || actual > maximum) {
            errors.add(issue("READING_WORD_COUNT", "passage", null,
                    "Đoạn đọc " + exercise.getCefrLevel() + " phải có " + minimum + "–" + maximum
                            + " từ; hiện có " + actual + " từ"));
        }
    }

    private void validateItems(
            PracticeSkill skill,
            List<SkillExerciseItem> items,
            List<ExerciseContentIssueResponse> errors,
            List<ExerciseContentIssueResponse> warnings,
            Phase phase) {
        if (items == null) {
            return;
        }
        for (SkillExerciseItem item : items) {
            if (item == null) {
                errors.add(issue("ITEM_REQUIRED", "items", null, "Câu hỏi không được để trống"));
                continue;
            }
            Short position = item.getPosition();
            if (item.getItemType() == null || !ALLOWED_TYPES.get(skill).contains(item.getItemType())) {
                errors.add(issue("ITEM_TYPE_NOT_ALLOWED", "items.itemType", position,
                        "Dạng câu hỏi không phù hợp với kỹ năng " + skill));
                continue;
            }
            if (item.getPrompt() == null || !item.getPrompt().isObject()) {
                errors.add(issue("PROMPT_INVALID", "items.prompt", position,
                        "Nội dung câu hỏi phải là một JSON object"));
                continue;
            }
            if (isBlank(item.getExpectedAnswer())) {
                errors.add(issue("EXPECTED_ANSWER_REQUIRED", "items.expectedAnswer", position,
                        "Đáp án chuẩn không được để trống"));
            } else if (item.getExpectedAnswer().length() > 500) {
                errors.add(issue("EXPECTED_ANSWER_TOO_LONG", "items.expectedAnswer", position,
                        "Đáp án chuẩn tối đa 500 ký tự"));
            }
            validateAcceptedAnswers(item, errors);
            validateByType(skill, item, errors);
            if (isBlank(item.getExplanationVi())) {
                ExerciseContentIssueResponse issue = issue(
                        "EXPLANATION_REQUIRED",
                        "items.explanationVi",
                        position,
                        "Câu hỏi cần có giải thích tiếng Việt");
                if (phase == Phase.PUBLISH) {
                    errors.add(issue);
                } else {
                    warnings.add(issue);
                }
            }
        }
    }

    private void validateAcceptedAnswers(
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        JsonNode accepted = item.getAcceptedAnswers();
        if (accepted == null || accepted.isNull()) {
            return;
        }
        if (!accepted.isArray()) {
            errors.add(issue("ACCEPTED_ANSWERS_INVALID", "items.acceptedAnswers", item.getPosition(),
                    "Danh sách đáp án thay thế phải là một JSON array"));
            return;
        }
        for (JsonNode answer : accepted) {
            if (!answer.isTextual() || answer.asText().isBlank()) {
                errors.add(issue("ACCEPTED_ANSWERS_INVALID", "items.acceptedAnswers", item.getPosition(),
                        "Mỗi đáp án thay thế phải là chuỗi không rỗng"));
                return;
            }
        }
    }

    private void validateByType(
            PracticeSkill skill,
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        switch (item.getItemType()) {
            case MULTIPLE_CHOICE -> validateMultipleChoice(item, errors);
            case TRUE_FALSE_NG -> validateTrueFalse(skill, item, errors);
            case FILL_BLANK -> validateFillBlank(item, errors);
            case MATCHING -> validateMatching(item, errors);
            case ERROR_CORRECTION -> requirePromptText(item, "sentence", errors);
            case ORDERING -> validateOrdering(item, errors);
        }
    }

    private void validateMultipleChoice(
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        requirePromptText(item, "question", errors);
        JsonNode options = item.getOptions();
        if (options == null || !options.isArray() || options.size() != 4) {
            errors.add(issue("MCQ_OPTIONS", "items.options", item.getPosition(),
                    "Câu trắc nghiệm phải có đúng 4 lựa chọn A–D"));
            return;
        }
        Set<String> keys = new HashSet<>();
        Set<String> texts = new HashSet<>();
        for (JsonNode option : options) {
            String key = text(option, "key").toUpperCase(Locale.ROOT);
            String optionText = normalizeText(text(option, "text"));
            if (!key.isBlank()) {
                keys.add(key);
            }
            if (!optionText.isBlank()) {
                texts.add(optionText);
            }
        }
        if (!keys.equals(Set.of("A", "B", "C", "D"))) {
            errors.add(issue("MCQ_KEYS", "items.options", item.getPosition(),
                    "Khóa lựa chọn phải gồm đúng A, B, C, D"));
        }
        if (texts.size() != 4) {
            errors.add(issue("MCQ_DUPLICATE_OPTIONS", "items.options", item.getPosition(),
                    "Bốn lựa chọn phải có nội dung khác nhau"));
        }
        String answer = safe(item.getExpectedAnswer()).trim().toUpperCase(Locale.ROOT);
        if (!keys.contains(answer)) {
            errors.add(issue("MCQ_ANSWER", "items.expectedAnswer", item.getPosition(),
                    "Đáp án trắc nghiệm phải là một khóa lựa chọn hợp lệ"));
        }
    }

    private void validateTrueFalse(
            PracticeSkill skill,
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        requirePromptText(item, "statement", errors);
        Set<String> allowed = skill == PracticeSkill.READING
                ? Set.of("TRUE", "FALSE", "NOT_GIVEN")
                : Set.of("TRUE", "FALSE");
        if (!allowed.contains(safe(item.getExpectedAnswer()).trim().toUpperCase(Locale.ROOT))) {
            errors.add(issue("TRUE_FALSE_ANSWER", "items.expectedAnswer", item.getPosition(),
                    "Đáp án Đúng/Sai không hợp lệ cho kỹ năng " + skill));
        }
    }

    private void validateFillBlank(
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        String sentence = text(item.getPrompt(), "sentence");
        if (sentence.isBlank() || countMatches(BLANK_PATTERN, sentence) != 1) {
            errors.add(issue("FILL_BLANK_SENTENCE", "items.prompt.sentence", item.getPosition(),
                    "Câu điền từ phải có đúng một chỗ trống ___"));
        }
    }

    private void validateOrdering(
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        JsonNode tokens = item.getPrompt().get("tokens");
        if (tokens == null || !tokens.isArray() || tokens.size() < 2) {
            errors.add(issue("ORDERING_TOKENS", "items.prompt.tokens", item.getPosition(),
                    "Câu sắp xếp phải có ít nhất hai token"));
            return;
        }
        List<String> normalizedTokens = new ArrayList<>();
        for (JsonNode token : tokens) {
            if (!token.isTextual() || normalizeOrdering(token.asText()).isBlank()) {
                errors.add(issue("ORDERING_TOKENS", "items.prompt.tokens", item.getPosition(),
                        "Mỗi token sắp xếp phải là chuỗi không rỗng"));
                return;
            }
            normalizedTokens.add(normalizeOrdering(token.asText()));
        }
        String expected = normalizeOrdering(item.getExpectedAnswer());
        if (!isConcatenationOfTokens(expected, normalizedTokens, new boolean[normalizedTokens.size()], 0)) {
            errors.add(issue("ORDERING_ANSWER", "items.expectedAnswer", item.getPosition(),
                    "Đáp án sắp xếp phải dùng đúng và đủ các token"));
        }
    }

    private void validateMatching(
            SkillExerciseItem item,
            List<ExerciseContentIssueResponse> errors) {
        JsonNode left = item.getPrompt().get("left");
        JsonNode right = item.getPrompt().get("right");
        Set<String> leftKeys = objectKeys(left);
        Set<String> rightKeys = objectKeys(right);
        if (leftKeys.isEmpty() || leftKeys.size() != size(left)
                || rightKeys.isEmpty() || rightKeys.size() != size(right)
                || leftKeys.size() != rightKeys.size()) {
            errors.add(issue("MATCHING_SIDES", "items.prompt", item.getPosition(),
                    "Hai vế nối phải có cùng số phần tử và khóa không trùng"));
            return;
        }

        Set<String> usedLeft = new HashSet<>();
        Set<String> usedRight = new HashSet<>();
        String[] pairs = safe(item.getExpectedAnswer()).split(",");
        for (String pair : pairs) {
            Matcher matcher = MATCH_PAIR_PATTERN.matcher(pair.trim());
            if (!matcher.matches()
                    || !leftKeys.contains(matcher.group(1))
                    || !rightKeys.contains(matcher.group(2))
                    || !usedLeft.add(matcher.group(1))
                    || !usedRight.add(matcher.group(2))) {
                errors.add(issue("MATCHING_ANSWER", "items.expectedAnswer", item.getPosition(),
                        "Đáp án nối phải ghép mỗi khóa trái với đúng một khóa phải"));
                return;
            }
        }
        if (usedLeft.size() != leftKeys.size() || usedRight.size() != rightKeys.size()) {
            errors.add(issue("MATCHING_ANSWER", "items.expectedAnswer", item.getPosition(),
                    "Đáp án nối phải bao phủ toàn bộ hai vế"));
        }
    }

    private void requirePromptText(
            SkillExerciseItem item,
            String field,
            List<ExerciseContentIssueResponse> errors) {
        if (text(item.getPrompt(), field).isBlank()) {
            errors.add(issue("PROMPT_FIELD_REQUIRED", "items.prompt." + field, item.getPosition(),
                    "Thiếu nội dung " + field + " của câu hỏi"));
        }
    }

    private static Set<String> objectKeys(JsonNode array) {
        Set<String> keys = new HashSet<>();
        if (array == null || !array.isArray()) {
            return keys;
        }
        for (JsonNode element : array) {
            String key = text(element, "key");
            String value = text(element, "text");
            if (!key.isBlank() && !value.isBlank()) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static int size(JsonNode node) {
        return node != null && node.isArray() ? node.size() : 0;
    }

    private static boolean isConcatenationOfTokens(
            String expected,
            List<String> tokens,
            boolean[] used,
            int offset) {
        if (offset == expected.length()) {
            for (boolean tokenUsed : used) {
                if (!tokenUsed) {
                    return false;
                }
            }
            return true;
        }
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (!used[i] && expected.startsWith(token, offset)) {
                used[i] = true;
                if (isConcatenationOfTokens(expected, tokens, used, offset + token.length())) {
                    return true;
                }
                used[i] = false;
            }
        }
        return false;
    }

    private static int countWords(String value) {
        int count = 0;
        Matcher matcher = WORD_PATTERN.matcher(value);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static int countMatches(Pattern pattern, String value) {
        int count = 0;
        Matcher matcher = pattern.matcher(value);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return "";
        }
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText().trim() : "";
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String normalizeText(String value) {
        return safe(value).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String normalizeOrdering(String value) {
        return safe(value).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static ExerciseContentIssueResponse issue(
            String code,
            String field,
            Short position,
            String message) {
        return new ExerciseContentIssueResponse(code, field, position, message);
    }

    private static Map<CefrLevel, Integer> readingTargets() {
        Map<CefrLevel, Integer> targets = new EnumMap<>(CefrLevel.class);
        targets.put(CefrLevel.A1, 80);
        targets.put(CefrLevel.A2, 120);
        targets.put(CefrLevel.B1, 180);
        targets.put(CefrLevel.B2, 250);
        targets.put(CefrLevel.C1, 350);
        return Map.copyOf(targets);
    }
}
