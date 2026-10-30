package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Picks the report's strengths and weaknesses from the numbers (spec §5.2); the AI only words them.
 * <ul>
 *   <li>Only skills measured by the test count; speaking is never ranked.</li>
 *   <li>A skill a full level or more below the overall CEFR is always a weakness.</li>
 *   <li>Strengths: highest level, then largest gain, among skills at or above the overall level.</li>
 *   <li>Weaknesses: lowest level, then smallest gain, among skills at or below the overall level.</li>
 *   <li>A skill is never both; without a placement result the gain is not used.</li>
 * </ul>
 */
public final class StrengthWeaknessRanker {

    public static final int MAX_PER_SIDE = 3;

    private StrengthWeaknessRanker() {
    }

    public record Ranking(List<LearnerSkill> strengths, List<LearnerSkill> weaknesses) {
    }

    public static Ranking rank(List<SkillMetric> metrics, CefrLevel overall, boolean placementSkipped) {
        List<SkillMetric> ranked = metrics.stream()
                .filter(metric -> metric.inTest() && metric.cefrAfter() != null)
                .toList();
        int overallRank = overall.ordinal();

        Comparator<SkillMetric> strongestFirst = Comparator
                .comparingInt((SkillMetric metric) -> metric.cefrAfter().ordinal())
                .thenComparingInt(metric -> placementSkipped ? 0 : gain(metric))
                .thenComparingInt(StrengthWeaknessRanker::score)
                .reversed()
                .thenComparing(SkillMetric::skill);
        Comparator<SkillMetric> weakestFirst = Comparator
                .comparingInt((SkillMetric metric) -> metric.cefrAfter().ordinal())
                .thenComparingInt(metric -> placementSkipped ? 0 : gain(metric))
                .thenComparingInt(StrengthWeaknessRanker::score)
                .thenComparing(SkillMetric::skill);

        List<LearnerSkill> weaknesses = new ArrayList<>(ranked.stream()
                .filter(metric -> metric.cefrAfter().ordinal() <= overallRank - 1)
                .sorted(weakestFirst)
                .limit(MAX_PER_SIDE)
                .map(SkillMetric::skill)
                .toList());

        List<LearnerSkill> strengths = ranked.stream()
                .filter(metric -> metric.cefrAfter().ordinal() >= overallRank)
                .sorted(strongestFirst)
                .limit(MAX_PER_SIDE)
                .map(SkillMetric::skill)
                .toList();

        ranked.stream()
                .filter(metric -> metric.cefrAfter().ordinal() <= overallRank)
                .filter(metric -> !weaknesses.contains(metric.skill()) && !strengths.contains(metric.skill()))
                .sorted(weakestFirst)
                .limit(Math.max(0, MAX_PER_SIDE - weaknesses.size()))
                .forEach(metric -> weaknesses.add(metric.skill()));

        return new Ranking(strengths, List.copyOf(weaknesses));
    }

    private static int gain(SkillMetric metric) {
        Integer gain = metric.levelGain();
        return gain == null ? 0 : gain;
    }

    private static int score(SkillMetric metric) {
        return metric.scoreAfter() == null ? 0 : metric.scoreAfter();
    }
}
