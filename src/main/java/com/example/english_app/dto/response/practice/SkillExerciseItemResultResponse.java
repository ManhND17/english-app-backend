package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A graded question: the student's answer next to the right one and why. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SkillExerciseItemResultResponse {
    private Long id;
    private Short position;
    private ExerciseItemType itemType;
    private JsonNode prompt;
    private JsonNode options;
    /** Null when left blank. */
    private String answer;
    private boolean correct;
    private String expectedAnswer;
    private String explanationVi;
}
