package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationPriority;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record TodayPlanCandidate(
        TodayPlanItemType type,
        String title,
        String description,
        LearnerSkill skill,
        JsonNode target,
        JsonNode navigation,
        RecommendationReasonCode reasonCode,
        JsonNode reasonParams,
        RecommendationPriority priority,
        int estimatedMinutes,
        int completedUnits,
        int totalUnits,
        JsonNode sourceSnapshot,
        RecommendationFeatures features,
        LocalDateTime deadline) {

    /** The same activity shown for another reason (keeping the streak). */
    public TodayPlanCandidate withReason(RecommendationReasonCode reason, JsonNode params) {
        return new TodayPlanCandidate(type, title, description, skill, target, navigation, reason, params, priority,
                estimatedMinutes, completedUnits, totalUnits, sourceSnapshot, features, deadline);
    }
}
