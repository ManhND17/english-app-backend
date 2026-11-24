package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.RecommendationEvent;
import com.example.english_app.entity.adaptive.TodayPlanItem;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.TodayPlanItemStatus;
import com.example.english_app.repository.adaptive.RecommendationEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Writes the recommendation log (adaptive v2 §4.5): one row when an item is first shown, then its start, completion,
 * mastery gain and reward as the plan is reconciled with what the learner did.
 */
@Component
@RequiredArgsConstructor
public class RecommendationLog {

    public static final String ALGORITHM_VERSION = "v2";
    /** The plan is deterministic: a shown item was chosen with probability 1. */
    private static final BigDecimal DETERMINISTIC = BigDecimal.ONE.setScale(4, RoundingMode.UNNECESSARY);
    /** Mastery points that count as a full learning gain in the reward. */
    static final double FULL_GAIN_POINTS = 10;

    private final RecommendationEventRepository repository;
    private final RecommendationScorer scorer;
    private final ObjectMapper objectMapper;

    /** An item shown for the first time in today's plan (or shown again after being dropped). */
    public record Shown(TodayPlanItem item, TodayPlanCandidate candidate) {
    }

    public void shown(Long studentId, List<Shown> shown, List<LearnerSkillState> skillStates, LocalDateTime now) {
        if (shown.isEmpty()) return;
        Map<LearnerSkill, BigDecimal> mastery = mastery(skillStates);
        repository.saveAll(shown.stream().map(entry -> {
            TodayPlanCandidate candidate = entry.candidate();
            RecommendationScorer.Score score = scorer.breakdown(candidate);
            return RecommendationEvent.builder()
                    .studentId(studentId)
                    .planItemId(entry.item().getId())
                    .recommendationId(entry.item().getRecommendationId())
                    .type(candidate.type())
                    .skill(candidate.skill())
                    .target(candidate.target())
                    .features(features(candidate.features(), score, candidate.priority() != null))
                    .score(BigDecimal.valueOf(score.density()).setScale(6, RoundingMode.HALF_UP))
                    .propensity(DETERMINISTIC)
                    .algorithmVersion(ALGORITHM_VERSION)
                    .shownAt(now)
                    .masteryBefore(candidate.skill() == null ? null : mastery.get(candidate.skill()))
                    .build();
        }).toList());
    }

    /** Records starts and completions found by reconciling today's items, with the gain and reward. */
    public void track(List<TodayPlanItem> items, List<LearnerSkillState> skillStates, LocalDateTime now) {
        Map<Long, TodayPlanItem> byId = items.stream().filter(item -> item.getId() != null)
                .collect(Collectors.toMap(TodayPlanItem::getId, Function.identity(), (a, b) -> a));
        if (byId.isEmpty()) return;
        List<RecommendationEvent> open = repository.findByPlanItemIdInAndCompletedAtIsNull(byId.keySet());
        Map<LearnerSkill, BigDecimal> mastery = mastery(skillStates);
        for (RecommendationEvent event : open) {
            TodayPlanItem item = byId.get(event.getPlanItemId());
            boolean started = item.getStatus() == TodayPlanItemStatus.IN_PROGRESS
                    || item.getStatus() == TodayPlanItemStatus.COMPLETED;
            if (started && event.getStartedAt() == null) {
                event.setStartedAt(now);
            }
            if (item.getStatus() == TodayPlanItemStatus.COMPLETED) {
                event.setCompletedAt(Objects.requireNonNullElse(item.getCompletedAt(), now));
                event.setMasteryAfter(event.getSkill() == null ? null : mastery.get(event.getSkill()));
                event.setReward(BigDecimal.valueOf(reward(true, event.getMasteryBefore(), event.getMasteryAfter()))
                        .setScale(4, RoundingMode.HALF_UP));
            }
        }
        repository.saveAll(open);
    }

    /** Reward = 0.5 × completed + 0.5 × min(1, mastery gain / 10); a drop in mastery counts as no gain. */
    static double reward(boolean completed, BigDecimal before, BigDecimal after) {
        double gain = before == null || after == null ? 0 : Math.max(0, after.doubleValue() - before.doubleValue());
        return 0.5 * (completed ? 1 : 0) + 0.5 * Math.min(1, gain / FULL_GAIN_POINTS);
    }

    private ObjectNode features(RecommendationFeatures features, RecommendationScorer.Score score, boolean hard) {
        ObjectNode node = objectMapper.createObjectNode()
                .put("need", round(features.need()))
                .put("confidence", round(features.confidence()))
                .put("goal", features.goal())
                .put("roadmap", features.roadmap())
                .put("fit", round(score.fit()))
                .put("effect", round(score.effect()))
                .put("spacing", round(score.spacing()))
                .put("priority", round(score.priority()))
                .put("value", round(score.value()))
                .put("hardPriority", hard);
        if (features.predictedCorrect() != null) node.put("predictedCorrect", round(features.predictedCorrect()));
        if (features.hoursSincePractice() != null) node.put("hoursSincePractice", round(features.hoursSincePractice()));
        if (features.hoursToDeadline() != null) node.put("hoursToDeadline", round(features.hoursToDeadline()));
        return node;
    }

    private static Map<LearnerSkill, BigDecimal> mastery(List<LearnerSkillState> states) {
        return states.stream().filter(state -> state.getMastery() != null)
                .collect(Collectors.toMap(LearnerSkillState::getSkill, LearnerSkillState::getMastery, (a, b) -> a));
    }

    private static double round(double value) {
        return Math.round(value * 10000) / 10000.0;
    }
}
