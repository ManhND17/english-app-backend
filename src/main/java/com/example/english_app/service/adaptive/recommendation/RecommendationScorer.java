package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationPriority;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the daily plan from the candidates: hard-priority assignments first, then the lessons of the roadmap's current
 * day that fit the time budget (at least one, the rest wait for the next date) beside the due word review, then the
 * rest by learning value per minute within the budget, keeping at least two skills and a cap per type and per skill.
 */
@Component
@RequiredArgsConstructor
public class RecommendationScorer {

    private final AdaptiveRecommendationProperties properties;

    /**
     * @param roadmapFixed today's plan already gave its roadmap lessons: they are all kept, none is cut or added, so
     *                     the day's share does not change while the learner works through it
     */
    public List<TodayPlanCandidate> select(List<TodayPlanCandidate> candidates, int budgetMinutes,
                                           boolean roadmapFixed) {
        List<TodayPlanCandidate> distinct = candidates.stream()
                .filter(this::valid)
                .collect(java.util.stream.Collectors.toMap(
                        this::identity,
                        candidate -> candidate,
                        this::prefer,
                        java.util.LinkedHashMap::new))
                .values().stream().toList();

        Comparator<TodayPlanCandidate> urgentOrder = Comparator
                .comparing((TodayPlanCandidate candidate) -> candidate.priority() == RecommendationPriority.P0 ? 0 : 1)
                .thenComparing(TodayPlanCandidate::deadline,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(this::identity);
        Comparator<TodayPlanCandidate> scoreOrder = Comparator
                .comparingDouble(this::score).reversed()
                .thenComparing(this::identity);

        List<TodayPlanCandidate> selected = new ArrayList<>();
        distinct.stream().filter(candidate -> candidate.priority() != null)
                .sorted(urgentOrder).forEach(selected::add);
        List<TodayPlanCandidate> roadmap = distinct.stream().filter(this::roadmapDay).toList();
        TodayPlanCandidate dueReview = distinct.stream().filter(this::dueReview).findFirst().orElse(null);
        int left = budgetMinutes - minutes(selected);
        int reserved = dueReview != null && dueReview.estimatedMinutes() <= left ? dueReview.estimatedMinutes() : 0;
        selected.addAll(roadmapFixed ? roadmap : roadmapShare(roadmap, left - reserved));
        if (dueReview != null && dueReview.estimatedMinutes() <= budgetMinutes - minutes(selected)) {
            selected.add(dueReview);
        }

        List<TodayPlanCandidate> regular = distinct.stream()
                .filter(candidate -> candidate.priority() == null && !roadmapDay(candidate)
                        && !selected.contains(candidate))
                .sorted(scoreOrder)
                .toList();
        SelectionState state = SelectionState.from(selected);
        int remaining = budgetMinutes - minutes(selected);

        if (selected.isEmpty()) {
            for (TodayPlanCandidate candidate : regular) {
                if (canAdd(candidate, remaining, state)) {
                    selected.add(candidate);
                    state.add(candidate);
                    remaining -= candidate.estimatedMinutes();
                    break;
                }
            }
        }
        if (state.skills.size() < 2) {
            for (TodayPlanCandidate candidate : regular) {
                if (!selected.contains(candidate) && candidate.skill() != null
                        && !state.skills.contains(candidate.skill())
                        && canAdd(candidate, remaining, state)) {
                    selected.add(candidate);
                    state.add(candidate);
                    remaining -= candidate.estimatedMinutes();
                    break;
                }
            }
        }
        while (true) {
            TodayPlanCandidate best = null;
            double bestValue = -1;
            for (TodayPlanCandidate candidate : regular) {
                if (selected.contains(candidate) || !canAdd(candidate, remaining, state)) continue;
                double value = diversified(candidate, state);
                if (value > bestValue) {
                    best = candidate;
                    bestValue = value;
                }
            }
            if (best == null) break;
            selected.add(best);
            state.add(best);
            remaining -= best.estimatedMinutes();
        }
        return List.copyOf(selected);
    }

    /**
     * Value per minute, shrunk once for every item of the same skill already in the plan: the gain of another
     * activity on a skill just practised is smaller, so the plan spreads over skills without a hard quota.
     */
    double diversified(TodayPlanCandidate candidate, SelectionState state) {
        int sameSkill = candidate.skill() == null ? 0 : state.skillCounts.getOrDefault(candidate.skill(), 0);
        return score(candidate) * Math.pow(properties.getDiversityFactor(), sameSkill);
    }

    /** The parts of a candidate's score; {@code density} orders the plan. */
    public record Score(double need, double fit, double effect, double spacing, double priority, double value,
                        double density) {
    }

    /**
     * Expected learning gain per minute (adaptive v2 §4.2): value = need × fit × effect × spacing × priority, and
     * density = value / minutes, the greedy order of the knapsack of the daily time budget (Dantzig, 1957).
     */
    public Score breakdown(TodayPlanCandidate candidate) {
        RecommendationFeatures f = candidate.features();
        double fit = f.predictedCorrect() == null ? 1 : Math.exp(-Math.pow(f.predictedCorrect()
                - properties.getTargetCorrect(), 2) / (2 * Math.pow(properties.getFitWidth(), 2)));
        double effect = properties.getEffect().getOrDefault(candidate.type(), 1.0);
        double spacing = f.hoursSincePractice() == null ? 1
                : Math.min(1, Math.max(0, f.hoursSincePractice()) / properties.getSpacingHours());
        double deadline = f.hoursToDeadline() == null ? 0
                : Math.min(1, Math.max(0, 1 - f.hoursToDeadline() / properties.getDeadlineHours()));
        var weights = properties.getPriority();
        double priority = 1 + weights.getGoal() * (f.goal() ? 1 : 0) + weights.getRoadmap() * (f.roadmap() ? 1 : 0)
                + weights.getDeadline() * deadline;
        double value = clamp(f.need()) * fit * effect * spacing * priority;
        return new Score(clamp(f.need()), fit, effect, spacing, priority, value,
                value / Math.max(1, candidate.estimatedMinutes()));
    }

    public double score(TodayPlanCandidate candidate) {
        return breakdown(candidate).density();
    }

    private static double clamp(double value) {
        return Math.min(1, Math.max(0, value));
    }

    /**
     * The roadmap lessons that fit {@code minutes}, current day first. The first lesson of the current day, and of the
     * next day when the learner is stuck, always comes, so a short budget still moves the roadmap on.
     */
    private List<TodayPlanCandidate> roadmapShare(List<TodayPlanCandidate> roadmap, int minutes) {
        List<TodayPlanCandidate> share = new ArrayList<>();
        Set<Boolean> started = new HashSet<>();
        int left = minutes;
        for (TodayPlanCandidate candidate : roadmap.stream().sorted(Comparator.comparing(this::aheadOfDay)).toList()) {
            boolean ahead = aheadOfDay(candidate);
            if (started.contains(ahead) && candidate.estimatedMinutes() > left) continue;
            share.add(candidate);
            started.add(ahead);
            left -= candidate.estimatedMinutes();
        }
        return share;
    }

    private boolean aheadOfDay(TodayPlanCandidate candidate) {
        return candidate.reasonParams() != null && candidate.reasonParams().hasNonNull("stalledDay");
    }

    private boolean dueReview(TodayPlanCandidate candidate) {
        return candidate.priority() == null && candidate.type() == TodayPlanItemType.VOCABULARY_REVIEW
                && candidate.reasonCode() == RecommendationReasonCode.SRS_DUE;
    }

    private static int minutes(List<TodayPlanCandidate> candidates) {
        return candidates.stream().mapToInt(TodayPlanCandidate::estimatedMinutes).sum();
    }

    private boolean roadmapDay(TodayPlanCandidate candidate) {
        return candidate.priority() == null && (candidate.type() == TodayPlanItemType.ROADMAP_MODULE
                || candidate.type() == TodayPlanItemType.ROADMAP_CHECKPOINT);
    }

    private boolean valid(TodayPlanCandidate candidate) {
        return candidate != null && candidate.type() != null && candidate.target() != null
                && candidate.navigation() != null && candidate.reasonCode() != null
                && candidate.estimatedMinutes() > 0 && candidate.totalUnits() > 0
                && candidate.completedUnits() < candidate.totalUnits();
    }

    private boolean canAdd(TodayPlanCandidate candidate, int remaining, SelectionState state) {
        if (candidate.estimatedMinutes() > remaining) return false;
        int typeLimit = candidate.type() == TodayPlanItemType.PRONUNCIATION
                || candidate.type() == TodayPlanItemType.ASSIGNMENT
                || candidate.type() == TodayPlanItemType.SKILL_EXERCISE ? 2 : 1;
        if (state.typeCounts.getOrDefault(candidate.type(), 0) >= typeLimit) return false;
        return candidate.skill() == null || state.skillCounts.getOrDefault(candidate.skill(), 0) < 2;
    }

    private TodayPlanCandidate prefer(TodayPlanCandidate left, TodayPlanCandidate right) {
        if (left.priority() != null && right.priority() == null) return left;
        if (right.priority() != null && left.priority() == null) return right;
        return score(left) >= score(right) ? left : right;
    }

    private String identity(TodayPlanCandidate candidate) {
        return candidate.type().name() + ":" + candidate.target().toString();
    }

    static final class SelectionState {
        private final EnumMap<TodayPlanItemType, Integer> typeCounts = new EnumMap<>(TodayPlanItemType.class);
        private final EnumMap<LearnerSkill, Integer> skillCounts = new EnumMap<>(LearnerSkill.class);
        private final Set<LearnerSkill> skills = new HashSet<>();

        static SelectionState from(List<TodayPlanCandidate> candidates) {
            SelectionState state = new SelectionState();
            candidates.forEach(state::add);
            return state;
        }

        void add(TodayPlanCandidate candidate) {
            typeCounts.merge(candidate.type(), 1, Integer::sum);
            if (candidate.skill() != null) {
                skillCounts.merge(candidate.skill(), 1, Integer::sum);
                skills.add(candidate.skill());
            }
        }
    }
}
