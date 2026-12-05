package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class RoadmapCandidateSource implements TodayPlanCandidateSource {

    /** Roadmap done count when today's item was made; today's progress is counted from it. */
    static final String BASELINE_DONE = "baselineDone";

    private final ObjectMapper objectMapper;
    private final AdaptiveRecommendationProperties properties;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        if (context.roadmapProgress() == null
                || context.roadmapProgress().getCurrentModuleKey() == null) {
            return List.of();
        }
        RoadmapModule module = findModule(
                context.roadmapProgress().getMilestones(),
                context.roadmapProgress().getCurrentModuleKey());
        if (module == null || Boolean.TRUE.equals(module.getCompleted())) return List.of();
        int done = module.getDoneCount() == null ? 0 : module.getDoneCount();
        int total = module.getTotalCount() == null ? module.getItemCount() : module.getTotalCount();
        int dailyUnits = Math.min(dailyQuota(module.getType()), total - done);
        if (dailyUnits <= 0) return List.of();
        LearnerSkill skill = skill(module.getType());
        int estimate = estimatedMinutes(module.getType(), dailyUnits);

        ObjectNode target = objectMapper.createObjectNode()
                .put("roadmapVersion", context.roadmapProgress().getRoadmapVersion())
                .put("moduleKey", module.getModuleKey());
        ObjectNode navigation = objectMapper.createObjectNode()
                .put("route", "ROADMAP_MODULE")
                .put("moduleType", module.getType())
                .put("moduleKey", module.getModuleKey());
        if (module.getTopicId() != null) navigation.put("topicId", module.getTopicId());
        if (isSkillExerciseModule(module.getType())
                && module.getContentItemIds() != null
                && !module.getContentItemIds().isEmpty()) {
            navigation.put("exerciseId", module.getContentItemIds().getFirst());
        }

        ArrayNode ids = objectMapper.createArrayNode();
        module.getContentItemIds().forEach(ids::add);
        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.set("contentItemIds", ids);
        snapshot.put("moduleKey", module.getModuleKey());
        snapshot.put("roadmapVersion", context.roadmapProgress().getRoadmapVersion());
        snapshot.put(BASELINE_DONE, done);
        snapshot.put("dailyUnits", dailyUnits);

        return List.of(new TodayPlanCandidate(
                TodayPlanItemType.ROADMAP_MODULE,
                module.getTitle(),
                skill,
                target,
                navigation,
                RecommendationReasonCode.ROADMAP_NEXT,
                objectMapper.createObjectNode()
                        .put("week", context.roadmapProgress().getCurrentWeek())
                        .put("dailyUnits", dailyUnits),
                null,
                estimate,
                0,
                dailyUnits,
                snapshot,
                CandidateSupport.skillNeed(context, skill, true, null, null),
                null));
    }

    private int dailyQuota(String type) {
        return switch (type) {
            case "VOCABULARY" -> properties.getRoadmapDailyWords();
            case "IPA_PRONUNCIATION" -> properties.getRoadmapDailyPhonemes();
            case "SPEAKING" -> properties.getRoadmapDailyScenarios();
            default -> 1;
        };
    }

    private int estimatedMinutes(String type, int units) {
        double minutes = switch (type) {
            case "VOCABULARY" -> units * properties.getRoadmapMinutesPerWord();
            case "IPA_PRONUNCIATION" -> units * properties.getRoadmapMinutesPerPhoneme();
            case "SPEAKING" -> units * 8.0;
            case "READING", "LISTENING" -> units * 10.0;
            case "GRAMMAR" -> units * 7.0;
            default -> units * 5.0;
        };
        return Math.max(1, (int) Math.ceil(minutes));
    }

    private RoadmapModule findModule(List<RoadmapMilestone> milestones, String key) {
        if (milestones == null) return null;
        return milestones.stream()
                .flatMap(week -> week.getModules().stream())
                .filter(module -> key.equals(module.getModuleKey()))
                .findFirst()
                .orElse(null);
    }

    private LearnerSkill skill(String type) {
        return switch (type) {
            case "SPEAKING" -> LearnerSkill.SPEAKING;
            case "IPA_PRONUNCIATION" -> LearnerSkill.PRONUNCIATION;
            case "READING" -> LearnerSkill.READING;
            case "LISTENING" -> LearnerSkill.LISTENING;
            case "GRAMMAR" -> LearnerSkill.GRAMMAR;
            default -> LearnerSkill.VOCABULARY;
        };
    }

    private boolean isSkillExerciseModule(String type) {
        return "READING".equals(type) || "LISTENING".equals(type) || "GRAMMAR".equals(type);
    }
}
