package com.example.english_app.service.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static com.example.english_app.util.TextUtils.isBlank;
import static com.example.english_app.util.TextUtils.normalize;

/**
 * Grades the questions of a skill exercise against their stored answers (docs/skill_practice/skill_practice_design.md §6).
 * Pure: no database and no AI, so a submission is graded the same way every time.
 */
public final class ExerciseGrader {

    private ExerciseGrader() {
    }

    public static boolean isCorrect(SkillExerciseItem item, String answer) {
        return isCorrect(item.getItemType(), answer, item.getExpectedAnswer(), item.getAcceptedAnswers());
    }

    /** A blank answer is wrong. {@code acceptedAnswers} (a JSON array of strings) only applies to typed items. */
    public static boolean isCorrect(ExerciseItemType type, String answer, String expected, JsonNode acceptedAnswers) {
        if (isBlank(answer) || expected == null) {
            return false;
        }
        return switch (type) {
            case MULTIPLE_CHOICE, TRUE_FALSE_NG -> choiceKey(answer).equals(choiceKey(expected));
            case FILL_BLANK, ERROR_CORRECTION -> {
                String typed = typedText(answer);
                yield typed.equals(typedText(expected)) || accepted(acceptedAnswers).contains(typed);
            }
            case ORDERING -> typedText(answer).equals(typedText(expected));
            case MATCHING -> pairs(answer).equals(pairs(expected));
        };
    }

    /** Correct answers out of the total, as 0–100. */
    public static short score(int correct, int total) {
        return total == 0 ? 0 : (short) Math.round(correct * 100.0 / total);
    }

    /** "b", " B " and, for true/false/not given, "not given" or "NOT-GIVEN" are the same key. */
    private static String choiceKey(String text) {
        return text.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
    }

    /** Case, extra spaces and curly quotes ignored, as in the mini-games; a final full stop too. */
    private static String typedText(String text) {
        String normalized = normalize(text);
        return normalized.endsWith(".") ? normalized.substring(0, normalized.length() - 1).trim() : normalized;
    }

    private static Set<String> accepted(JsonNode acceptedAnswers) {
        if (acceptedAnswers == null || !acceptedAnswers.isArray()) {
            return Set.of();
        }
        return StreamSupport.stream(acceptedAnswers.spliterator(), false)
                .filter(JsonNode::isTextual)
                .map(node -> typedText(node.asText()))
                .collect(Collectors.toSet());
    }

    /** "1-c, 2-a,3-b" as a set of pairs, so their order does not matter; one wrong pair makes the item wrong. */
    private static Set<String> pairs(String text) {
        return Arrays.stream(text.split(","))
                .map(pair -> pair.replaceAll("\\s+", "").toLowerCase(Locale.ROOT))
                .filter(pair -> !pair.isEmpty())
                .collect(Collectors.toSet());
    }
}
