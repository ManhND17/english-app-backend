package com.example.english_app.dto.response.practice;

import java.util.List;

public record SkillExerciseGenerationResponse(
        int requestedCount,
        int generatedCount,
        int failedCount,
        List<AdminSkillExerciseResponse> generated,
        List<SkillExerciseGenerationFailureResponse> failed,
        List<SkillExerciseGenerationWarningResponse> warnings) {

    public SkillExerciseGenerationResponse {
        generated = List.copyOf(generated);
        failed = List.copyOf(failed);
        warnings = List.copyOf(warnings);
    }
}
