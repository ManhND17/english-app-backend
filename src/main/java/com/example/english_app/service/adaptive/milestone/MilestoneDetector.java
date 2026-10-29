package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.MilestoneType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Pure milestone rules. Database reads and idempotent writes belong to the consumer/service. */
@Component
@RequiredArgsConstructor
public class MilestoneDetector {

    private final ObjectMapper objectMapper;

    public List<MilestoneCandidate> detectState(
            int currentStreak,
            int totalActivities,
            List<SkillMastery> practisedSkills) {
        List<MilestoneCandidate> result = new ArrayList<>();
        for (int threshold : MilestoneCatalog.STREAK_THRESHOLDS) {
            if (currentStreak >= threshold) {
                result.add(new MilestoneCandidate(
                        MilestoneType.STREAK,
                        Integer.toString(threshold),
                        objectMapper.createObjectNode().put("streak", threshold)));
            }
        }
        for (int threshold : MilestoneCatalog.ACTIVITY_THRESHOLDS) {
            if (totalActivities >= threshold) {
                result.add(new MilestoneCandidate(
                        MilestoneType.ACTIVITY_COUNT,
                        Integer.toString(threshold),
                        objectMapper.createObjectNode()
                                .put("threshold", threshold)
                                .put("activityCount", totalActivities)));
            }
        }
        for (SkillMastery skill : practisedSkills) {
            if (skill.mastery() == null) continue;
            for (int threshold : MilestoneCatalog.SKILL_THRESHOLDS) {
                if (skill.mastery().compareTo(BigDecimal.valueOf(threshold)) >= 0) {
                    result.add(new MilestoneCandidate(
                            MilestoneType.SKILL_MASTERY,
                            skill.skill() + ":" + threshold,
                            objectMapper.createObjectNode()
                                    .put("skill", skill.skill())
                                    .put("threshold", threshold)
                                    .put("mastery", skill.mastery())));
                }
            }
        }
        return List.copyOf(result);
    }

    public MilestoneCandidate detectRoadmap(LearningEventType type, JsonNode payload) {
        JsonNode safePayload = payload == null ? objectMapper.createObjectNode() : payload;
        int version = requiredNonNegativeInt(safePayload, "roadmapVersion", type);
        return switch (type) {
            case ROADMAP_MODULE_COMPLETED -> {
                int week = requiredPositiveInt(safePayload, "weekNumber", type);
                String moduleKey = requiredText(safePayload, "moduleKey", type);
                yield new MilestoneCandidate(
                        MilestoneType.ROADMAP_MODULE,
                        version + ":" + moduleKey,
                        objectMapper.createObjectNode()
                                .put("roadmapVersion", version)
                                .put("weekNumber", week)
                                .put("moduleKey", moduleKey));
            }
            case ROADMAP_WEEK_COMPLETED -> {
                int week = requiredPositiveInt(safePayload, "weekNumber", type);
                yield new MilestoneCandidate(
                        MilestoneType.ROADMAP_WEEK,
                        version + ":" + week,
                        objectMapper.createObjectNode()
                                .put("roadmapVersion", version)
                                .put("weekNumber", week));
            }
            case ROADMAP_COMPLETED -> new MilestoneCandidate(
                    MilestoneType.ROADMAP,
                    Integer.toString(version),
                    objectMapper.createObjectNode().put("roadmapVersion", version));
            default -> throw new IllegalArgumentException("Unsupported roadmap milestone event: " + type);
        };
    }

    private int requiredNonNegativeInt(JsonNode payload, String field, LearningEventType type) {
        JsonNode value = payload.path(field);
        if (!value.canConvertToInt() || value.asInt() < 0) {
            throw new IllegalArgumentException(type + " payload has invalid " + field);
        }
        return value.asInt();
    }

    private int requiredPositiveInt(JsonNode payload, String field, LearningEventType type) {
        JsonNode value = payload.path(field);
        if (!value.canConvertToInt() || value.asInt() <= 0) {
            throw new IllegalArgumentException(type + " payload has invalid " + field);
        }
        return value.asInt();
    }

    private String requiredText(JsonNode payload, String field, LearningEventType type) {
        String value = payload.path(field).asText("").trim();
        if (value.isBlank()) {
            throw new IllegalArgumentException(type + " payload is missing " + field);
        }
        return value;
    }

    public record SkillMastery(String skill, BigDecimal mastery) {
    }
}
