package com.example.english_app.service.assessment;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the AI feedback before it is stored (spec §5.3): the fixed shape, one entry per chosen strength / weakness
 * and no other skill, length limits, Vietnamese, and no number that is not in the data sent to the AI.
 */
public final class FinalFeedbackValidator {

    static final int MAX_SUMMARY = 700;
    static final int MAX_TEXT = 200;
    /** A number on its own (not the digit of a CEFR level such as B1). */
    private static final Pattern NUMBER = Pattern.compile("(?<![\\p{L}\\d])\\d+(?:[.,]\\d+)?(?![\\p{L}\\d])");
    private static final Pattern VIETNAMESE = Pattern.compile("[àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđ]",
            Pattern.CASE_INSENSITIVE);

    private FinalFeedbackValidator() {
    }

    /** Problems found; empty means the feedback can be stored. */
    public static List<String> validate(JsonNode feedback, JsonNode data) {
        List<String> problems = new ArrayList<>();
        if (feedback == null || !feedback.isObject()) {
            return List.of("not a JSON object");
        }
        String summary = feedback.path("summary").asText("");
        if (summary.isBlank() || summary.length() > MAX_SUMMARY) {
            problems.add("summary missing or too long");
        } else if (!VIETNAMESE.matcher(summary).find()) {
            problems.add("summary not in Vietnamese");
        }
        checkEntries(feedback.path("strengths"), data.path("strengths"), false, problems);
        checkEntries(feedback.path("weaknesses"), data.path("weaknesses"), true, problems);

        Set<String> allowed = numbers(data.toString());
        Set<String> used = numbers(textsOf(feedback));
        used.removeAll(allowed);
        if (!used.isEmpty()) {
            problems.add("numbers not in the data: " + used);
        }
        return problems;
    }

    private static void checkEntries(JsonNode entries, JsonNode expected, boolean withAdvice, List<String> problems) {
        if (!entries.isArray() || entries.size() != expected.size()) {
            problems.add("expected " + expected.size() + " entries, got " + (entries.isArray() ? entries.size() : "none"));
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            JsonNode entry = entries.get(i);
            if (!expected.get(i).asText().equals(entry.path("skill").asText())) {
                problems.add("entry " + i + " has skill " + entry.path("skill").asText() + ", expected "
                        + expected.get(i).asText());
            }
            checkText(entry.path("text").asText(""), "text " + i, problems);
            if (withAdvice) {
                checkText(entry.path("advice").asText(""), "advice " + i, problems);
            }
        }
    }

    private static void checkText(String text, String label, List<String> problems) {
        if (text.isBlank() || text.length() > MAX_TEXT) {
            problems.add(label + " missing or longer than " + MAX_TEXT);
        }
    }

    private static String textsOf(JsonNode feedback) {
        StringBuilder all = new StringBuilder(feedback.path("summary").asText(""));
        for (String side : List.of("strengths", "weaknesses")) {
            feedback.path(side).forEach(entry -> all.append(' ').append(entry.path("text").asText(""))
                    .append(' ').append(entry.path("advice").asText("")));
        }
        return all.toString();
    }

    private static Set<String> numbers(String text) {
        Set<String> found = new HashSet<>();
        Matcher matcher = NUMBER.matcher(text);
        while (matcher.find()) {
            // "1.240" and "1,240" are how Vietnamese and English write 1240.
            found.add(matcher.group().replaceAll("[.,]", ""));
        }
        return found;
    }
}
