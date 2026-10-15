package com.example.english_app.util;

import java.util.Locale;

/** Small text helpers shared by services. */
public final class TextUtils {

    private TextUtils() {
    }

    public static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** Text compared regardless of case, extra spaces and curly quotes; null becomes "". */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('’', '\'').replace('‘', '\'')
                .trim().replaceAll("\s+", " ").toLowerCase(Locale.ROOT);
    }
}
