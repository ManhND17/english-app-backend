package com.example.english_app.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class QuestionAnswerRequest {
    /** Option key ("A".."D") for choice games, the typed word for Word Scramble and Fill Context. */
    @NotBlank(message = "Answer is required")
    @Size(max = 255)
    private String answer;

    /** Client-generated id of this answer; resending it returns the stored result instead of answering twice. */
    @NotBlank(message = "Attempt ID is required")
    @Size(max = 64)
    private String attemptId;
}
