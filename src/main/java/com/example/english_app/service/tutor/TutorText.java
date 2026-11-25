package com.example.english_app.service.tutor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TutorText {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]{2,}");
    private static final int MAX_KEYWORDS = 16;

    private TutorText() {
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String sha256(String text) {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Every string value of a JSON document, in order, e.g. the question and options of an exercise item. */
    public static List<String> strings(String json) {
        List<String> values = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return values;
        }
        try {
            collect(JSON.readTree(json), values);
        } catch (Exception e) {
            values.add(json);
        }
        return values;
    }

    static List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        collect(node, values);
        return values;
    }

    private static void collect(JsonNode node, List<String> values) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isValueNode()) {
            String text = node.asText().strip();
            if (!text.isEmpty()) {
                values.add(text);
            }
            return;
        }
        node.forEach(child -> collect(child, values));
    }

    /**
     * Words of a question joined with OR for to_tsquery. Only letters and digits survive, so the result cannot carry
     * tsquery syntax from the user.
     */
    static String keywordQuery(String question) {
        List<String> words = new ArrayList<>();
        Matcher matcher = WORD.matcher(question.toLowerCase());
        while (matcher.find() && words.size() < MAX_KEYWORDS) {
            if (!words.contains(matcher.group())) {
                words.add(matcher.group());
            }
        }
        return String.join(" | ", words);
    }

    public static String shorten(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String compact = text.replaceAll("\\s+", " ").strip();
        return compact.length() <= maxChars ? compact : compact.substring(0, maxChars - 1) + "…";
    }

    static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
