package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.GameType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnsweredQuestionResponse {
    private Long questionId;
    private Short position;
    private GameType gameType;
    private String answer;
    private Boolean correct;
    private String correctAnswer;
    private Short xpEarned;
}
