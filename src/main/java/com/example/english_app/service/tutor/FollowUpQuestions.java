package com.example.english_app.service.tutor;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Ví dụ khác?" or "còn cái thứ hai thì sao" says nothing on its own, so searching for sources with it finds nothing
 * useful. Such a follow-up is searched together with the question before it; the model still gets the question as
 * written. Rules only, no extra model call.
 */
public final class FollowUpQuestions {

    private static final int SHORT_WORDS = 4;
    // Accents are removed first, so "vi du khac" also matches "ví dụ khác".
    private static final Pattern FOLLOW_UP = Pattern.compile(
            "\\b(vi du khac|them vi du|giai thich them|noi ro hon|cai (do|nay|kia|thu \\w+)|no|chung|"
                    + "dieu do|vay thi|con .* thi sao|tai sao vay|sao vay|the con|"
                    + "another example|more examples?|what about|why is that|explain more|it|that|this|those|them)\\b");

    private FollowUpQuestions() {
    }

    /** The text to search sources with; {@code previousQuestion} is the asker's question just before, if any. */
    public static String searchQuery(String question, String previousQuestion) {
        if (previousQuestion == null || previousQuestion.isBlank() || !isFollowUp(question)) {
            return question;
        }
        return previousQuestion.strip() + "\n" + question.strip();
    }

    static boolean isFollowUp(String question) {
        String plain = plain(question);
        return plain.split("\\s+").length <= SHORT_WORDS || FOLLOW_UP.matcher(plain).find();
    }

    private static String plain(String text) {
        String withoutAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D');
        return withoutAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").strip();
    }
}
