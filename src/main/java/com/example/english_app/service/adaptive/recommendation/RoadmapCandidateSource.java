package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapDayStatus;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapStageDay;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.service.adaptive.roadmap.RoadmapDayStatusService;
import com.example.english_app.service.practice.SkillExerciseService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One candidate per module that still has lessons on the current day of the current stage. A day the learner has
 * practised on {@code stall-days} earlier dates without finishing the lessons offered those dates also brings the next
 * day in, so one hard lesson cannot hold the stage. A stage whose lessons are all done but whose checkpoint is not
 * passed gives the checkpoint.
 */
@Component
@RequiredArgsConstructor
public class RoadmapCandidateSource implements TodayPlanCandidateSource {

    private final ObjectMapper objectMapper;
    private final AdaptiveRoadmapProperties properties;
    private final RoadmapDayStatusService dayStatusService;
    private final SkillExerciseService skillExerciseService;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        RoadmapProgressResponse progress = context.roadmapProgress();
        if (progress == null || progress.getMilestones() == null) return List.of();
        if (progress.getPendingCheckpointWeek() != null) {
            return stage(progress, progress.getPendingCheckpointWeek())
                    .map(stage -> List.of(checkpoint(context, progress, stage)))
                    .orElse(List.of());
        }
        if (progress.getCurrentWeek() == null || progress.getCurrentDay() == null) return List.of();
        RoadmapMilestone stage = stage(progress, progress.getCurrentWeek()).orElse(null);
        if (stage == null || stage.getModules() == null) return List.of();

        int currentDay = progress.getCurrentDay();
        boolean stalled = dayStatusService.current(context.studentId(), progress, context.planDate())
                .map(RoadmapDayStatus::stalled)
                .orElse(false);
        Integer nextDay = stalled ? nextOpenDay(stage, currentDay) : null;

        List<TodayPlanCandidate> candidates = new ArrayList<>();
        for (RoadmapModule module : stage.getModules()) {
            if (Boolean.TRUE.equals(module.getCompleted()) || module.getDays() == null) continue;
            for (RoadmapModuleDay day : module.getDays()) {
                if (Boolean.TRUE.equals(day.getCompleted())) continue;
                if (day.getDayNumber() == currentDay) {
                    candidates.add(candidate(context, progress, module, day, null));
                } else if (nextDay != null && day.getDayNumber() == nextDay) {
                    candidates.add(candidate(context, progress, module, day, currentDay));
                }
            }
        }
        candidates.forEach(candidate -> recordLessonsLeft(candidate, candidates));
        return candidates;
    }

    private Optional<RoadmapMilestone> stage(RoadmapProgressResponse progress, int week) {
        return progress.getMilestones().stream()
                .filter(milestone -> Objects.equals(milestone.getWeekNumber(), week))
                .findFirst();
    }

    private Integer nextOpenDay(RoadmapMilestone stage, int currentDay) {
        if (stage.getDays() == null) return null;
        return stage.getDays().stream()
                .filter(day -> day.getDayNumber() > currentDay && !day.isCompleted())
                .map(RoadmapStageDay::getDayNumber)
                .findFirst()
                .orElse(null);
    }

    private TodayPlanCandidate checkpoint(TodayPlanContext context, RoadmapProgressResponse progress,
                                          RoadmapMilestone stage) {
        ObjectNode target = objectMapper.createObjectNode()
                .put("roadmapVersion", progress.getRoadmapVersion())
                .put("week", stage.getWeekNumber());
        return new TodayPlanCandidate(
                TodayPlanItemType.ROADMAP_CHECKPOINT,
                "Kiểm tra cuối chặng: " + stage.getTitle(),
                LearnerSkill.VOCABULARY,
                target,
                objectMapper.createObjectNode()
                        .put("route", "ROADMAP_CHECKPOINT")
                        .put("weekNumber", stage.getWeekNumber()),
                RecommendationReasonCode.ROADMAP_NEXT,
                objectMapper.createObjectNode().put("week", stage.getWeekNumber()),
                null,
                properties.getCheckpoint().getEstimatedMinutes(),
                0,
                1,
                target.deepCopy(),
                CandidateSupport.skillNeed(context, LearnerSkill.VOCABULARY, true, null, null),
                null);
    }

    private TodayPlanCandidate candidate(TodayPlanContext context, RoadmapProgressResponse progress,
                                         RoadmapModule module, RoadmapModuleDay day, Integer stalledDay) {
        LearnerSkill skill = skill(module.getType());
        List<Long> contentIds = day.getContentItemIds();
        ArrayNode ids = objectMapper.createArrayNode();
        contentIds.forEach(ids::add);

        ObjectNode target = objectMapper.createObjectNode()
                .put("roadmapVersion", progress.getRoadmapVersion())
                .put("moduleKey", module.getModuleKey())
                .put("week", progress.getCurrentWeek())
                .put("day", day.getDayNumber());
        ObjectNode navigation = objectMapper.createObjectNode()
                .put("route", "ROADMAP_MODULE")
                .put("moduleType", module.getType())
                .put("moduleKey", module.getModuleKey())
                .put("dayNumber", day.getDayNumber());
        if (module.getTopicId() != null) navigation.put("topicId", module.getTopicId());
        List<Long> remainingIds = day.getRemainingContentItemIds() == null || day.getRemainingContentItemIds().isEmpty()
                ? contentIds
                : day.getRemainingContentItemIds();
        ObjectNode destination = destination(module, remainingIds);
        if (isSkillExerciseModule(module.getType())) navigation.put("exerciseId", destination.get("exerciseId").asLong());
        navigation.set("contentItemIds", ids.deepCopy());
        ArrayNode remaining = navigation.putArray("remainingContentItemIds");
        remainingIds.forEach(remaining::add);
        if (destination.has("route")) navigation.set("destination", destination);
        int doneBefore = day.getDoneCount() == null ? 0 : day.getDoneCount();

        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.set("contentItemIds", ids);
        snapshot.put("moduleKey", module.getModuleKey());
        snapshot.put("moduleType", module.getType());
        snapshot.put("roadmapVersion", progress.getRoadmapVersion());
        snapshot.put("unitsDoneBefore", doneBefore);

        ObjectNode reasonParams = objectMapper.createObjectNode()
                .put("week", progress.getCurrentWeek())
                .put("day", day.getDayNumber());
        if (stalledDay != null) reasonParams.put("stalledDay", stalledDay);

        return new TodayPlanCandidate(
                TodayPlanItemType.ROADMAP_MODULE,
                module.getTitle(),
                skill,
                target,
                navigation,
                RecommendationReasonCode.ROADMAP_NEXT,
                reasonParams,
                null,
                estimatedMinutes(module.getType(), remainingIds.size()),
                doneBefore,
                contentIds.size(),
                snapshot,
                CandidateSupport.skillNeed(context, skill, true, null, null),
                null);
    }

    /**
     * The screen of the first lesson still to do, shaped like the navigation of the plan's own items (route and ids), so
     * the app opens it the same way as a grammar exercise or a weak phoneme. A revised exercise opens its published
     * version: the roadmap keeps the first version's id, which students can no longer open once archived.
     */
    private ObjectNode destination(RoadmapModule module, List<Long> remainingIds) {
        ObjectNode destination = objectMapper.createObjectNode();
        Long first = remainingIds.getFirst();
        switch (module.getType()) {
            case "VOCABULARY" -> {
                if (module.getTopicId() == null) break;
                destination.put("route", "VOCABULARY_TOPIC").put("topicId", module.getTopicId());
                remainingIds.forEach(destination.putArray("vocabularyIds")::add);
            }
            case "IPA_PRONUNCIATION" -> {
                destination.put("route", "IPA_PHONEME").put("phonemeId", first);
                remainingIds.forEach(destination.putArray("phonemeIds")::add);
            }
            case "SPEAKING" -> destination.put("route", "SPEAKING_SESSION").put("scenarioId", first);
            case "READING", "LISTENING", "GRAMMAR" -> destination.put("route", "SKILL_EXERCISE")
                    .put("exerciseId", skillExerciseService.currentPublishedId(first).orElse(first))
                    .put("skill", module.getType());
            default -> {
            }
        }
        return destination;
    }

    /**
     * How many lessons of the candidate's day were still to do when it was offered: a date whose share was all done
     * finishes the day only when the share was all of them (admin roadmap metrics).
     */
    private void recordLessonsLeft(TodayPlanCandidate candidate, List<TodayPlanCandidate> all) {
        int day = candidate.target().path("day").asInt();
        long left = all.stream().filter(other -> other.target().path("day").asInt() == day).count();
        ((ObjectNode) candidate.sourceSnapshot()).put("dayLessonsLeft", left);
    }

    private int estimatedMinutes(String type, int units) {
        return Math.max(1, (int) Math.ceil(units * properties.minutesPerItem(type)));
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
