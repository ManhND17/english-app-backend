package com.example.english_app.util;

import java.util.Locale;

public final class EmailUtils {

    private EmailUtils() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
