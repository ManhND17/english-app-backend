package com.example.english_app.util;

public final class CsvCell {

    private CsvCell() {
    }

    /**
     * Quotes a value for CSV. A value starting with = + - @ (or a tab/CR) is prefixed with an apostrophe so a
     * spreadsheet shows it as text instead of running it as a formula (CSV injection through a user-chosen name).
     */
    public static String escape(String value) {
        String text = value == null ? "" : value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
