package com.example.english_app.dto.response.ipa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.io.Serializable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SyllableScoreDto(
        String syllable,
        Short accuracyScore,
        String scoreLevel,
        String color
) implements Serializable {
    private static final long serialVersionUID = 1L;

    public SyllableScoreDto {
        if (scoreLevel == null || scoreLevel.isBlank()) {
            scoreLevel = classifyScoreLevel(accuracyScore);
        }
        if (color == null || color.isBlank()) {
            color = classifyColor(accuracyScore);
        }
    }

    public SyllableScoreDto(String syllable, Short accuracyScore) {
        this(
                syllable,
                accuracyScore,
                classifyScoreLevel(accuracyScore),
                classifyColor(accuracyScore)
        );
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

    private static String classifyColor(Short score) {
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
