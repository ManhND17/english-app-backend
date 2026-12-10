package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.MinigameRoundStatus;
import com.example.english_app.entity.vocabulary.MinigameRound;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A word round. Every screen gets the round fields; playing adds the questions, completing adds the word's new
 * schedule and the topic progress, and a history list has the round fields only.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MinigameRoundResponse {
    private Long roundId;
    private Long vocabularyId;
    private String word;
    private Short topicId;
    private MinigameRoundStatus status;
    private Short score;
    private Integer correctCount;
    private Integer xpEarned;
    private Integer durationSeconds;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;

    private List<QuestionResponse> answered;
    private QuestionResponse currentQuestion;

    private LearningStatus learningStatus;
    private LocalDateTime nextReviewAt;
    private TopicProgressResponse topic;

    /** The round fields, for the caller to add what its screen needs. */
    public static MinigameRoundResponseBuilder of(MinigameRound round) {
        return MinigameRoundResponse.builder()
                .roundId(round.getId())
                .vocabularyId(round.getVocabulary() == null ? null : round.getVocabulary().getId())
                .word(round.getVocabulary() == null ? null : round.getVocabulary().getWord())
                .topicId(round.getVocabulary() == null ? null : round.getVocabulary().getTopic().getId())
                .status(round.getStatus())
                .score(round.getScore())
                .correctCount(round.getCorrectCount())
                .xpEarned(round.getXpEarned())
                .durationSeconds(round.getDurationSeconds())
                .startedAt(round.getStartedAt())
                .completedAt(round.getCompletedAt());
    }
}
