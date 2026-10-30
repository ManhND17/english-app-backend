package com.example.english_app.dto.request;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;

/**
 * POST /final-test/reports/{id}/next-roadmap. Every field is optional: a missing one keeps the report's suggestion.
 *
 * @param targetCefr        level to aim for; not below the level reached in the test
 * @param dailyStudyMinutes same range as the goal survey
 * @param focusSkills       replaces the suggested focus skills
 */
public record NextRoadmapRequest(
        CefrLevel targetCefr,
        @Min(value = 5, message = "Thời gian học mỗi ngày tối thiểu là 5 phút")
        @Max(value = 120, message = "Thời gian học mỗi ngày tối đa là 120 phút")
        Integer dailyStudyMinutes,
        List<LearnerSkill> focusSkills) {
}
