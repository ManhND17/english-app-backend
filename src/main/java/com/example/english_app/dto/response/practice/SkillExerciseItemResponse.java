package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A question while the attempt is open: what to show and nothing that gives the answer away. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SkillExerciseItemResponse {
    private Long id;
    private Short position;
    private ExerciseItemType itemType;
    private JsonNode prompt;
    private JsonNode options;

    public static SkillExerciseItemResponse from(SkillExerciseItem item) {
        return SkillExerciseItemResponse.builder()
                .id(item.getId())
                .position(item.getPosition())
                .itemType(item.getItemType())
                .prompt(item.getPrompt())
                .options(item.getOptions())
                .build();
    }
}
