package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A question of a word round. The answer fields are filled only once it is answered, so the expected answer never
 * reaches the app before that.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QuestionResponse {
    private Long questionId;
    private Short position;
    private GameType gameType;
    private JsonNode prompt;
    /** Keyed choices {@code [{"key": "A", "text": "..."}]}; absent for typed answers. */
    private JsonNode options;
    private String answer;
    private Boolean correct;
    private String correctAnswer;
    private Short xpEarned;

    public static QuestionResponse from(MinigameRoundQuestion question) {
        boolean answered = question.getAnsweredAt() != null;
        return QuestionResponse.builder()
                .questionId(question.getId())
                .position(question.getPosition())
                .gameType(question.getGameType())
                .prompt(question.getPrompt())
                .options(question.getOptions())
                .answer(answered ? question.getAnswer() : null)
                .correct(answered ? question.getCorrect() : null)
                .correctAnswer(answered ? question.getExpectedAnswer() : null)
                .xpEarned(answered ? question.getXpEarned() : null)
                .build();
    }
}
