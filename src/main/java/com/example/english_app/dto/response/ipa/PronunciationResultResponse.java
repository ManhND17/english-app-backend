package com.example.english_app.dto.response.ipa;

import java.io.Serializable;
import java.util.List;

public record PronunciationResultResponse(
        Long practiceId,
        Long exampleWordId,
        Short phonemeId,
        Short overallScore,
        String scoreLevel,
        Short fluencyScore,
        Short completenessScore,
        Boolean stressCorrect,
        List<PhonemeScoreDto> phonemes,
        List<SyllableScoreDto> syllables
) implements Serializable {
    private static final long serialVersionUID = 1L;

    public PronunciationResultResponse(
            Long practiceId,
            Long exampleWordId,
            Short phonemeId,
            Short overallScore,
            String scoreLevel,
            Short fluencyScore,
            Short completenessScore,
            Boolean stressCorrect,
            List<PhonemeScoreDto> phonemes
    ) {
        this(practiceId, exampleWordId, phonemeId, overallScore, scoreLevel, fluencyScore, completenessScore, stressCorrect, phonemes, List.of());
    }

    public PronunciationResultResponse(
            Short overallScore,
            Short fluencyScore,
            Short completenessScore,
            Boolean stressCorrect,
            List<PhonemeScoreDto> phonemes
    ) {
        this(null, null, null, overallScore,
                overallScore != null && overallScore >= 80 ? "EXCELLENT" : (overallScore != null && overallScore >= 60 ? "GOOD" : "NEEDS_PRACTICE"),
                fluencyScore, completenessScore, stressCorrect, phonemes, List.of());
    }
}
