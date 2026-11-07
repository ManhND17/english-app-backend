package com.example.english_app.dto.response.ipa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.io.Serializable;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IpaPracticeDetailPayload(
        Short accuracyScore,
        List<PhonemeScoreDto> phonemes,
        List<SyllableScoreDto> syllables
) implements Serializable {
    private static final long serialVersionUID = 1L;

    public IpaPracticeDetailPayload {
        phonemes = phonemes != null ? phonemes : List.of();
        syllables = syllables != null ? syllables : List.of();
    }
}

