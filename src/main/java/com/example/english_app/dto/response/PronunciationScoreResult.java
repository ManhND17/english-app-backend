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

    @Builder.Default
    private List<PhonemeDetailResult> phonemes = Collections.emptyList();

    @Builder.Default
    private List<SyllableDetailResult> syllables = Collections.emptyList();

    public record PhonemeDetailResult(
            String phoneme,
            Short accuracyScore,
            String errorType
    ) implements Serializable {
        private static final long serialVersionUID = 1L;
    }

    public record SyllableDetailResult(
            String syllable,
            Short accuracyScore
    ) implements Serializable {
        private static final long serialVersionUID = 1L;
    }
}
