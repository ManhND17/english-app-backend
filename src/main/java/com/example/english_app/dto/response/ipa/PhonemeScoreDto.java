package com.example.english_app.dto.response.ipa;

import com.example.english_app.service.ipa.IpaSymbolMatcher;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.io.Serializable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PhonemeScoreDto(
        String phoneme,
        String expectedPhoneme,
        String recognizedPhoneme,
        Short accuracyScore,
        String errorType,
        String correctionHint,
        String scoreLevel,
        String color
) implements Serializable {
    private static final long serialVersionUID = 1L;

    public PhonemeScoreDto {
        if (expectedPhoneme == null || expectedPhoneme.isBlank()) {
            expectedPhoneme = phoneme;
        }
        if (recognizedPhoneme == null || recognizedPhoneme.isBlank()) {
            recognizedPhoneme = expectedPhoneme;
        }
        if (errorType == null || errorType.isBlank()) {
            errorType = normalizeErrorType(null, accuracyScore);
        }
        if (scoreLevel == null || scoreLevel.isBlank()) {
            scoreLevel = classifyScoreLevel(accuracyScore);
        }
        if (color == null || color.isBlank()) {
            color = classifyColor(accuracyScore);
        }
    }

    public PhonemeScoreDto(String phoneme, Short accuracyScore, String color) {
        this(
                phoneme,
                phoneme,
                phoneme,
                accuracyScore,
                normalizeErrorType(null, accuracyScore),
                IpaSymbolMatcher.buildCorrectionHint(phoneme, phoneme, accuracyScore, null, null),
                classifyScoreLevel(accuracyScore),
                color
        );
    }

    public PhonemeScoreDto(String phoneme, Short accuracyScore, String errorType, String color) {
        this(phoneme, phoneme, accuracyScore, errorType, null, color);
    }

    public PhonemeScoreDto(
            String expectedPhoneme,
            String recognizedPhoneme,
            Short accuracyScore,
            String rawErrorType,
            String customTipVi,
            String color
    ) {
        this(
                expectedPhoneme,
                expectedPhoneme,
                recognizedPhoneme != null && !recognizedPhoneme.isBlank() ? recognizedPhoneme : expectedPhoneme,
                accuracyScore,
                normalizeErrorType(rawErrorType, accuracyScore),
                IpaSymbolMatcher.buildCorrectionHint(
                        expectedPhoneme,
                        recognizedPhoneme,
                        accuracyScore,
                        normalizeErrorType(rawErrorType, accuracyScore),
                        customTipVi),
                classifyScoreLevel(accuracyScore),
                color != null ? color : classifyColor(accuracyScore)
        );
    }

    private static String normalizeErrorType(String errorType, Short accuracyScore) {
        if (errorType != null && !errorType.isBlank() && !"None".equalsIgnoreCase(errorType)) {
            return errorType;
        }
        return accuracyScore != null && accuracyScore < 60 ? "SUBSTITUTION" : "NONE";
    }

    public static String classifyScoreLevel(Short score) {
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

    public static String classifyColor(Short score) {
        if (score == null) {
            return "GRAY";
        }
        if (score >= 80) {
            return "GREEN";
        }
        if (score >= 60) {
            return "YELLOW";
        }
        return "RED";
    }
}
