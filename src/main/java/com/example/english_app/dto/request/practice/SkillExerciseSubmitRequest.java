package com.example.english_app.dto.request.practice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** The whole attempt at once. A question missing from {@code answers} or answered blank is graded wrong. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkillExerciseSubmitRequest {

    @NotNull(message = "answers is required")
    @Size(max = 8, message = "An exercise has at most 8 questions")
    @Valid
    @Builder.Default
    private List<Answer> answers = new ArrayList<>();

    /** Listening: how many times the audio was played; ignored for the other skills. */
    @Min(0)
    @Max(100)
    private Integer listenCount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Answer {
        @NotNull(message = "itemId is required")
        private Long itemId;

        @Size(max = 500, message = "Answer is at most 500 characters")
        private String answer;
    }
}
