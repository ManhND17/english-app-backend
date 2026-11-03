package com.example.english_app.dto.response.ipa;

import java.io.Serializable;

public record PhonemeScoreDto(
        String phoneme,
        String expectedPhoneme,
        String recognizedPhoneme,
        Short  accuracyScore,
        String errorType,
        String correctionHint,
        String scoreLevel,
        String color
) implements Serializable {
    private static final long serialVersionUID = 1L;

    public PhonemeScoreDto(String phoneme, Short accuracyScore, String color) {
        this(
                phoneme,
                phoneme,
                phoneme,
                accuracyScore,
                accuracyScore != null && accuracyScore < 60 ? "SUBSTITUTION" : "NONE",
                accuracyScore != null && accuracyScore < 60 ? "Chú ý phát âm rõ và đúng khẩu hình của âm này" : null,
                classifyScoreLevel(accuracyScore),
                color
        );
    }

    public PhonemeScoreDto(String phoneme, Short accuracyScore, String errorType, String color) {
        this(
                phoneme,
                phoneme,
                phoneme,
                accuracyScore,
                normalizeErrorType(errorType, accuracyScore),
                accuracyScore != null && accuracyScore < 60 ? "Chú ý phát âm rõ và đúng khẩu hình của âm này" : null,
                classifyScoreLevel(accuracyScore),
                color
        );
    }

    private static String normalizeErrorType(String errorType, Short accuracyScore) {
        if (errorType != null && !errorType.isBlank() && !"None".equalsIgnoreCase(errorType)) {
            return errorType;
        }
        return accuracyScore != null && accuracyScore < 60 ? "SUBSTITUTION" : "NONE";
    }

    private static String classifyScoreLevel(Short score) {
        if (score == null) {
            return "NONE";
        }
        if (score >= 80) {
            return "EXCELLENT";
        }
        if (score >= 60) {
            return "GOOD";
        }
        return "NEEDS_PRACTICE";
    }
}
