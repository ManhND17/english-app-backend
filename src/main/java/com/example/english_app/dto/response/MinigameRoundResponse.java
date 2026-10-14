package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.MinigameRoundStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** A word round as the app resumes it: the questions already answered and the one to play now. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinigameRoundResponse {
    private Long roundId;
    private Long vocabularyId;
    private String word;
    private Short topicId;
    private MinigameRoundStatus status;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private List<AnsweredQuestionResponse> answered;
    /** Null once all four questions are answered. */
    private QuestionResponse currentQuestion;
}
