package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PronunciationScoreResult {

    private String word;
    private Short overallScore;
    private Short accuracyScore;
    private Short fluencyScore;
    private Short completenessScore;
    private String scoreColor;
    private String scoreLevel;
    private String status;
    private String failureReason;

    @Builder.Default
    private List<PhonemeDetailResult> phonemes = Collections.emptyList();

    @Builder.Default
    private List<SyllableDetailResult> syllables = Collections.emptyList();

    public record PhonemeDetailResult(
            String phoneme,
            String recognizedPhoneme,
            Short accuracyScore,
            String errorType
    ) implements Serializable {
        private static final long serialVersionUID = 1L;

        public PhonemeDetailResult(String phoneme, Short accuracyScore, String errorType) {
            this(phoneme, phoneme, accuracyScore, errorType);
        }
    }

    public record SyllableDetailResult(
            String syllable,
            Short accuracyScore
    ) implements Serializable {
        private static final long serialVersionUID = 1L;
    }
}
