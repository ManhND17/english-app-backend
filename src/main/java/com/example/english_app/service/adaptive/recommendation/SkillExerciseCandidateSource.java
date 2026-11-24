package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reading, listening and grammar exercises for the skills the student is weak in or set as a goal
 * (docs/skill_practice/skill_practice_design.md §9.4). At most one per skill, so they never crowd out the rest of the plan.
 */
@Component
@RequiredArgsConstructor
public class SkillExerciseCandidateSource implements TodayPlanCandidateSource {

    static final double WEAK_MASTERY = 60;
    static final int RECENT_DAYS = 7;
    /** Highest level a skill exercise can have (ck_skill_exercise_cefr). */
    private static final CefrLevel HIGHEST_LEVEL = CefrLevel.C1;
    /** Matches no topic: an empty IN list is not portable JPQL. */
    private static final Set<Short> NO_TOPIC = Set.of((short) -1);

    private final SkillExerciseRepository exerciseRepository;
    private final ObjectMapper objectMapper;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        Set<Short> weekTopics = currentWeekTopics(context);
        Set<Long> roadmapExerciseIds = currentWeekExerciseIds(context);
        List<TodayPlanCandidate> candidates = new ArrayList<>();
        for (PracticeSkill practiceSkill : PracticeSkill.values()) {
            LearnerSkill skill = LearnerSkill.valueOf(practiceSkill.name());
            Optional<LearnerSkillState> state = context.skillStates().stream()
                    .filter(item -> item.getSkill() == skill)
                    .findFirst();
            boolean weak = state.map(LearnerSkillState::getMastery)
                    .filter(Objects::nonNull)
                    .map(value -> value.doubleValue() < WEAK_MASTERY)
                    .orElse(false);
            boolean goal = CandidateSupport.goalFocus(context, skill);
            if (!weak && !goal) continue;

            CefrLevel cefr = state.map(LearnerSkillState::getCefrLevel)
                    .orElse(context.profile() == null ? null : context.profile().getCefrLevel());
            if (cefr == null) continue;
            suggestion(context, practiceSkill, cefr, weekTopics, roadmapExerciseIds, weak)
                    .map(exercise -> candidate(context, exercise, skill, weak, goal, weekTopics))
                    .ifPresent(candidates::add);
        }
        return candidates;
    }

    /**
     * An exercise at the student's level. Once that level has run out, a weak skill steps one level down to
     * consolidate, and a skill that is only a goal (already good) steps one level up to keep it moving.
     */
    private Optional<SkillExercise> suggestion(TodayPlanContext context, PracticeSkill skill, CefrLevel cefr,
            Set<Short> weekTopics, Set<Long> excludedRoadmapExerciseIds, boolean weak) {
        Optional<SkillExercise> atLevel = find(context, skill, cefr, weekTopics, excludedRoadmapExerciseIds);
        if (atLevel.isPresent()) return atLevel;
        int next = cefr.ordinal() + (weak ? -1 : 1);
        if (next < 0 || next > HIGHEST_LEVEL.ordinal()) return Optional.empty();
        return find(context, skill, CefrLevel.values()[next], weekTopics, excludedRoadmapExerciseIds);
    }

    private Optional<SkillExercise> find(TodayPlanContext context, PracticeSkill skill, CefrLevel cefr,
            Set<Short> weekTopics, Set<Long> excludedRoadmapExerciseIds) {
        return exerciseRepository.findSuggestions(context.studentId(), skill, cefr,
                        context.now().minusDays(RECENT_DAYS), weekTopics.isEmpty() ? NO_TOPIC : weekTopics,
                        PageRequest.of(0, 5))
                .stream()
                .filter(e -> !excludedRoadmapExerciseIds.contains(e.getId()))
                .findFirst();
    }

    private TodayPlanCandidate candidate(TodayPlanContext context, SkillExercise exercise, LearnerSkill skill,
            boolean weak, boolean goal, Set<Short> weekTopics) {
        boolean roadmapTopic = exercise.getTopic() != null && weekTopics.contains(exercise.getTopic().getId());
        return new TodayPlanCandidate(
                TodayPlanItemType.SKILL_EXERCISE,
                exercise.getTitle(),
                skill,
                objectMapper.createObjectNode().put("exerciseId", exercise.getId()),
                objectMapper.createObjectNode().put("route", "SKILL_EXERCISE")
                        .put("exerciseId", exercise.getId())
                        .put("skill", exercise.getSkill().name()),
                weak ? RecommendationReasonCode.WEAK_SKILL : RecommendationReasonCode.GOAL_FOCUS,
                objectMapper.createObjectNode().put("skill", skill.name()),
                null,
                exercise.getEstimatedMinutes(),
                0,
                1,
                objectMapper.createObjectNode().put("exerciseId", exercise.getId())
                        .put("cefr", exercise.getCefrLevel().name()),
                0,
                CandidateSupport.weakness(context, skill),
                roadmapTopic ? 1 : 0,
                goal ? 1 : 0,
                1,
                null);
    }

    /** Topics of the vocabulary modules of the roadmap's current week; reading and listening on them come first. */
    private static Set<Short> currentWeekTopics(TodayPlanContext context) {
        if (context.roadmapProgress() == null || context.roadmapProgress().getCurrentWeek() == null
                || context.roadmapProgress().getMilestones() == null) {
            return Set.of();
        }
        return context.roadmapProgress().getMilestones().stream()
                .filter(week -> Objects.equals(week.getWeekNumber(), context.roadmapProgress().getCurrentWeek()))
                .map(RoadmapMilestone::getModules)
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .map(RoadmapModule::getTopicId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /** Skill exercise IDs of the current week's roadmap modules to avoid proposing them twice in Today Plan. */
    private static Set<Long> currentWeekExerciseIds(TodayPlanContext context) {
        if (context.roadmapProgress() == null || context.roadmapProgress().getCurrentWeek() == null
                || context.roadmapProgress().getMilestones() == null) {
            return Set.of();
        }
        return context.roadmapProgress().getMilestones().stream()
                .filter(week -> Objects.equals(week.getWeekNumber(), context.roadmapProgress().getCurrentWeek()))
                .map(RoadmapMilestone::getModules)
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(m -> "READING".equals(m.getType()) || "LISTENING".equals(m.getType()) || "GRAMMAR".equals(m.getType()))
                .map(RoadmapModule::getContentItemIds)
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .collect(Collectors.toSet());
    }
}
