package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.entity.adaptive.KnowledgeState;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.KnowledgeComponentType;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.adaptive.KnowledgeStateRepository;
import com.example.english_app.service.adaptive.model.Elo;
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
 * One reading, listening and grammar exercise per skill at the learner's level, for every skill: the score's need
 * makes a well mastered skill worth little, so it only enters a plan with room to spare (adaptive v2 §4.2).
 */
@Component
@RequiredArgsConstructor
public class SkillExerciseCandidateSource implements TodayPlanCandidateSource {

    static final double WEAK_MASTERY = 60;
    static final int RECENT_DAYS = 7;
    /** Answers at which the Elo estimate is trusted half way, as in the learner model. */
    private static final double CONFIDENCE_HALF_ANSWERS = 20;
    /** Highest level a skill exercise can have (ck_skill_exercise_cefr). */
    private static final CefrLevel HIGHEST_LEVEL = CefrLevel.C1;
    /** Matches no topic: an empty IN list is not portable JPQL. */
    private static final Set<Short> NO_TOPIC = Set.of((short) -1);

    private final SkillExerciseRepository exerciseRepository;
    private final ObjectMapper objectMapper;
    private final KnowledgeStateRepository knowledgeRepository;
    private final AdaptiveEloProperties eloProperties;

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

            CefrLevel cefr = state.map(LearnerSkillState::getCefrLevel)
                    .orElse(context.profile() == null ? null : context.profile().getCefrLevel());
            if (cefr == null) continue;
            suggestion(context, practiceSkill, cefr, weekTopics, roadmapExerciseIds, weak)
                    .map(exercise -> candidate(context, exercise, skill, cefr, weak, goal, weekTopics))
                    .ifPresent(candidates::add);
        }
        return candidates;
    }

    /**
     * An exercise at the student's level. Once that level has run out, a weak skill steps one level down to
     * consolidate, and any other skill steps one level up to keep it moving.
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
            CefrLevel learnerLevel, boolean weak, boolean goal, Set<Short> weekTopics) {
        boolean roadmapTopic = exercise.getTopic() != null && weekTopics.contains(exercise.getTopic().getId());
        GrammarPoint point = exercise.getGrammarPoint();
        RecommendationFeatures features = features(context, exercise, skill, learnerLevel, goal, roadmapTopic);
        var reasonParams = objectMapper.createObjectNode().put("skill", skill.name())
                .put("need", CandidateSupport.percent(features.need()))
                .put("masteryPct", CandidateSupport.percent(1 - features.need()))
                .put("predictedCorrectPct", CandidateSupport.percent(features.predictedCorrect()));
        if (point != null) reasonParams.put("grammarCode", point.getCode());
        return new TodayPlanCandidate(
                TodayPlanItemType.SKILL_EXERCISE,
                exercise.getTitle(),
                TodayPlanWording.exercise(exercise),
                skill,
                objectMapper.createObjectNode().put("exerciseId", exercise.getId()),
                objectMapper.createObjectNode().put("route", "SKILL_EXERCISE")
                        .put("exerciseId", exercise.getId())
                        .put("skill", exercise.getSkill().name()),
                weak ? RecommendationReasonCode.WEAK_SKILL
                        : goal ? RecommendationReasonCode.GOAL_FOCUS : RecommendationReasonCode.SKILL_REFRESH,
                reasonParams,
                null,
                exercise.getEstimatedMinutes(),
                0,
                1,
                objectMapper.createObjectNode().put("exerciseId", exercise.getId())
                        .put("cefr", exercise.getCefrLevel().name()),
                features,
                null);
    }

    /**
     * The gap of the exercise's own knowledge component (its grammar point, else the skill) and the chance of
     * answering it right, both from the learner's Elo rating. With few answers on the component its gap is pulled
     * towards the learner's gap in the whole skill, which is itself pulled towards the population's.
     */
    RecommendationFeatures features(TodayPlanContext context, SkillExercise exercise, LearnerSkill skill,
                                    CefrLevel learnerLevel, boolean goal, boolean roadmapTopic) {
        GrammarPoint point = exercise.getGrammarPoint();
        Optional<KnowledgeState> ability = point != null
                ? knowledgeRepository.findByStudentIdAndKcTypeAndKcKey(context.studentId(),
                        KnowledgeComponentType.GRAMMAR_POINT, point.getCode())
                : knowledgeRepository.findByStudentIdAndKcTypeAndKcKey(context.studentId(),
                        KnowledgeComponentType.SKILL, skill.name());
        double rating = ability.map(state -> state.getRating().doubleValue()).orElse(anchor(learnerLevel));
        int answers = ability.map(KnowledgeState::getAnswerCount).orElse(0);
        CefrLevel componentLevel = point != null && point.getCefrLevel() != null ? point.getCefrLevel() : learnerLevel;
        double mastery = Elo.expected(rating, anchor(componentLevel));
        double predicted = Elo.expected(rating, anchor(exercise.getCefrLevel()));
        double confidence = answers / (answers + CONFIDENCE_HALF_ANSWERS);
        Double hours = ability.map(KnowledgeState::getLastAnsweredAt)
                .map(last -> CandidateSupport.hoursBetween(last, context.now())).orElse(null);
        double skillNeed = CandidateSupport.skillNeed(context, skill, roadmapTopic, null, null).need();
        double need = confidence * (1 - mastery) + (1 - confidence) * skillNeed;
        return new RecommendationFeatures(need, confidence, predicted, hours, goal, roadmapTopic, null);
    }

    private double anchor(CefrLevel level) {
        return eloProperties.getCefrAnchors().get((level == null ? CefrLevel.B1 : level).ordinal());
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
