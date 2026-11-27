package com.example.english_app.dto.response.course;

import com.example.english_app.dto.response.WrongWordResponse;
import com.example.english_app.entity.enums.LearningStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Teacher's view of a student's vocabulary: words by learning status, topics played, words answered wrong most. */
@Data
@Builder
public class StudentVocabularyResponse {
    /** Words the student has started, by learning status (every status present, 0 when none). */
    private Map<LearningStatus, Long> statusCounts;
    private long totalWords;
    /** Words whose review is due now. */
    private long dueForReview;
    private List<Topic> topics;
    private List<WrongWordResponse> frequentlyWrongWords;

    @Data
    @Builder
    public static class Topic {
        private Short topicId;
        private String nameVi;
        private String nameEn;
        /** Words with at least one completed round, out of the topic's words in play. */
        private Long done;
        private Long total;
        private Long mastered;
        private Double averageScore;
    }

    /** One row of the paged word list. */
    @Data
    @Builder
    public static class Word {
        private Long vocabularyId;
        private String word;
        private String definitionVi;
        private String topicName;
        private LearningStatus status;
        private Short correctCount;
        private Short incorrectCount;
        private LocalDateTime lastPracticedAt;
        private LocalDateTime nextReviewAt;
    }
}
