package com.example.english_app.dto.response.ipa;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IpaPracticeHistoryResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long exampleWordId;
    private Short phonemeId;
    private String word;
    private String ipaTranscription;
    private String meaningVi;
    private Short overallScore;
    private String scoreLevel;
    private String scoreColor;
    private Short fluencyScore;
    private Short completenessScore;
    private Boolean stressCorrect;
    private LocalDateTime practicedAt;
}
