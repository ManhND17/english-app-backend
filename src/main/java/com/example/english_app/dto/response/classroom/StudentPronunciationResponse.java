package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.PhonemeType;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** Teacher's view of a student's IPA practice: totals, then each phoneme practised, weakest first. */
@Data
@Builder
public class StudentPronunciationResponse {
    private long practiceCount;
    private Double averageScore;
    private LocalDateTime lastPracticedAt;
    private long phonemesPracticed;
    private long phonemesTotal;
    private List<Phoneme> phonemes;

    @Data
    @Builder
    public static class Phoneme {
        private Short phonemeId;
        private String symbol;
        private String nameVi;
        private PhonemeType type;
        /** Sounds Vietnamese learners often get wrong. */
        private boolean commonVietnameseError;
        private long practiceCount;
        private Double averageScore;
        private Short bestScore;
    }

    /** One attempt in the paged practice history. */
    @Data
    @Builder
    public static class Practice {
        private Long id;
        private LocalDateTime practicedAt;
        private String word;
        private String ipaTranscription;
        private String meaningVi;
        private Short phonemeId;
        private String phonemeSymbol;
        private Short overallScore;
        private Short fluencyScore;
        private Short completenessScore;
        private Boolean stressCorrect;
    }
}
