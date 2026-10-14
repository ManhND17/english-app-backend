package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.MinigameRoundStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** A completed word round with the word's new review schedule and the topic progress after it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoundResultResponse {
    private Long roundId;
    private MinigameRoundStatus status;
    private Short score;
    private Integer correctCount;
    private Integer xpEarned;
    private Integer durationSeconds;
    private LocalDateTime completedAt;
    private List<AnsweredQuestionResponse> questions;
    private WordLearningResponse word;
    private TopicProgressResponse topic;
}
