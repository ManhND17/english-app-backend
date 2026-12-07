package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Extra speaking practice for a learner whose speaking is weak or a chosen focus. It never takes a scenario of the
 * roadmap, whose scenarios come on their own day, so it cannot pull a later day's lesson forward.
 */
@Component
@RequiredArgsConstructor
public class WeakSpeakingCandidateSource implements TodayPlanCandidateSource {

    /** Matches no scenario: an empty NOT IN list is not portable JPQL. */
    private static final Set<Integer> NO_SCENARIO = Set.of(-1);

    private final SpeakingScenarioRepository scenarioRepository;
    private final ObjectMapper objectMapper;
    private final AdaptiveRoadmapProperties roadmapProperties;

    @Override
    public List<TodayPlanCandidate> collect(TodayPlanContext context) {
        Optional<LearnerSkillState> state = context.skillStates().stream()
                .filter(item -> item.getSkill() == LearnerSkill.SPEAKING)
                .findFirst();
        boolean weak = state.map(LearnerSkillState::getMastery)
                .filter(Objects::nonNull)
                .map(value -> value.doubleValue() < SkillExerciseCandidateSource.WEAK_MASTERY)
                .orElse(false);
        boolean goal = CandidateSupport.goalFocus(context, LearnerSkill.SPEAKING);
        if (!weak && !goal) return List.of();
        CefrLevel cefr = state.map(LearnerSkillState::getCefrLevel)
                .orElse(context.profile() == null ? null : context.profile().getCefrLevel());
        if (cefr == null) return List.of();

        Set<Integer> roadmapScenarios = roadmapScenarioIds(context);
        return scenarioRepository.findPracticeSuggestions(context.studentId(), cefr,
                        roadmapScenarios.isEmpty() ? NO_SCENARIO : roadmapScenarios, PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .map(scenario -> List.of(candidate(context, scenario, weak)))
                .orElse(List.of());
    }

    private TodayPlanCandidate candidate(TodayPlanContext context, SpeakingScenario scenario, boolean weak) {
        return new TodayPlanCandidate(
                TodayPlanItemType.SPEAKING,
                scenario.getTitleVi(),
                TodayPlanWording.scenario(scenario),
                LearnerSkill.SPEAKING,
                objectMapper.createObjectNode().put("scenarioId", scenario.getId()),
                objectMapper.createObjectNode().put("route", "SPEAKING_SESSION").put("scenarioId", scenario.getId()),
                weak ? RecommendationReasonCode.WEAK_SKILL : RecommendationReasonCode.GOAL_FOCUS,
                objectMapper.createObjectNode().put("skill", LearnerSkill.SPEAKING.name()),
                null,
                Math.max(1, (int) Math.ceil(roadmapProperties.getMinutes().getScenario())),
                0,
                1,
                objectMapper.createObjectNode().put("scenarioId", scenario.getId())
                        .put("cefr", scenario.getCefrLevel().name()),
                CandidateSupport.skillNeed(context, LearnerSkill.SPEAKING, false,
                        CandidateSupport.hoursSinceSkillPractice(context, LearnerSkill.SPEAKING), null),
                null);
    }

    private Set<Integer> roadmapScenarioIds(TodayPlanContext context) {
        Set<Integer> ids = new HashSet<>();
        if (context.roadmap() == null || context.roadmap().getMilestones() == null) return ids;
        for (RoadmapMilestone milestone : context.roadmap().getMilestones()) {
            if (milestone.getModules() == null) continue;
            for (RoadmapModule module : milestone.getModules()) {
                if ("SPEAKING".equals(module.getType()) && module.getContentItemIds() != null) {
                    module.getContentItemIds().forEach(id -> ids.add(id.intValue()));
                }
            }
        }
        return ids;
    }
}
