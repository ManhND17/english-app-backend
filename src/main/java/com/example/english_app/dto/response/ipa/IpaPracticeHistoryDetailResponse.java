package com.example.english_app.dto.response.ipa;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IpaPracticeHistoryDetailResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long practiceId;
    private Long exampleWordId;
    private Short phonemeId;
    private String phonemeSymbol;
    private String word;
    private String ipaTranscription;
    private String meaningVi;
    private String wordAudioUrl;
    private String ttsUrl;
    private Short overallScore;
    private String scoreLevel;
    private String scoreColor;
    private Short fluencyScore;
    private Short completenessScore;
    private Boolean stressCorrect;
    private LocalDateTime practicedAt;

    @Builder.Default
    private List<PhonemeScoreDto> phonemes = Collections.emptyList();

    @Builder.Default
    private List<SyllableScoreDto> syllables = Collections.emptyList();
}

