package com.example.english_app.util;

public final class NameMasker {

    private NameMasker() {
    }

    /** "Nguyen Van An" becomes "N. V. An": enough to recognise a classmate, not enough to identify a stranger. */
    public static String mask(String fullName) {
        if (fullName == null || fullName.isBlank()) return "Học viên";
        String[] parts = fullName.trim().split("\s+");
        if (parts.length <= 1) return parts[0];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            sb.append(parts[i].charAt(0)).append(". ");
        }
        sb.append(parts[parts.length - 1]);
        return sb.toString();
    }
}
