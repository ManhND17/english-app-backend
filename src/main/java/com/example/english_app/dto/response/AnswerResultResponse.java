package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Result of one answer; {@code nextQuestion} is null after the fourth, then the app completes the round. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnswerResultResponse {
    private Long questionId;
    private Boolean correct;
    private String correctAnswer;
    private Short xpEarned;
    private Boolean speedBonus;
    private Integer totalXp;
    private Short currentStreak;
    private QuestionResponse nextQuestion;
}
