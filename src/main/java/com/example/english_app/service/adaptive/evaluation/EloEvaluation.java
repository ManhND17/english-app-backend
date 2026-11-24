package com.example.english_app.service.adaptive.evaluation;

import com.example.english_app.repository.adaptive.ModelEvaluationStore.EloAnswer;
import com.example.english_app.service.adaptive.model.Elo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Replays graded answers in time order the way {@code SkillMasteryModels} updates Elo, and scores the probability
 * of a right answer predicted before each answer of the test part (the latest answers), against two baselines.
 */
public final class EloEvaluation {

    /** CEFR level assumed when the item or the learner has none, as in production (B1). */
    private static final int DEFAULT_LEVEL = 2;
    /** Weight of the overall rate in the baselines' smoothed rates, in answers. */
    private static final double BASELINE_PRIOR_ANSWERS = 2;

    private EloEvaluation() {
    }

    public record Params(double studentAlpha, double studentBeta, double itemAlpha, double itemBeta) {
    }

    /** Elo with the given parameters. */
    public static Metrics evaluate(List<EloAnswer> answers, int testFrom, Params params, List<Double> anchors) {
        Map<String, double[]> abilities = new HashMap<>();
        Map<Long, double[]> difficulties = new HashMap<>();
        Metrics.Builder metrics = new Metrics.Builder();
        for (int i = 0; i < answers.size(); i++) {
            EloAnswer answer = answers.get(i);
            double[] ability = abilities.computeIfAbsent(knowledgeKey(answer),
                    key -> new double[] {anchor(anchors, answer.learnerLevel()), 0});
            double[] difficulty = difficulties.computeIfAbsent(answer.itemId(),
                    key -> new double[] {anchor(anchors, answer.itemLevel()), 0});
            Elo.Result result = Elo.update(ability[0], (int) ability[1], difficulty[0], (int) difficulty[1],
                    answer.correct(), params.studentAlpha(), params.studentBeta(), params.itemAlpha(),
                    params.itemBeta());
            if (i >= testFrom) {
                metrics.add(result.expected(), answer.correct());
            }
            ability[0] = result.ability();
            ability[1]++;
            difficulty[0] = result.difficulty();
            difficulty[1]++;
        }
        return metrics.build();
    }

    /** Baseline: the question's own rate of right answers so far. */
    public static Metrics itemMean(List<EloAnswer> answers, int testFrom) {
        return runningMean(answers, testFrom, answer -> "item:" + answer.itemId());
    }

    /** Baseline: the learner's own rate of right answers so far. */
    public static Metrics studentMean(List<EloAnswer> answers, int testFrom) {
        return runningMean(answers, testFrom, answer -> "student:" + answer.studentId());
    }

    /** Rate of right answers of the key so far, pulled towards the overall rate when the key has few answers. */
    private static Metrics runningMean(List<EloAnswer> answers, int testFrom, Function<EloAnswer, String> key) {
        Map<String, double[]> counts = new HashMap<>();
        double overallRight = 0;
        Metrics.Builder metrics = new Metrics.Builder();
        for (int i = 0; i < answers.size(); i++) {
            EloAnswer answer = answers.get(i);
            double overall = i == 0 ? 0.5 : overallRight / i;
            double[] count = counts.computeIfAbsent(key.apply(answer), k -> new double[2]);
            double predicted = (count[0] + BASELINE_PRIOR_ANSWERS * overall) / (count[1] + BASELINE_PRIOR_ANSWERS);
            if (i >= testFrom) {
                metrics.add(predicted, answer.correct());
            }
            count[0] += answer.correct() ? 1 : 0;
            count[1]++;
            overallRight += answer.correct() ? 1 : 0;
        }
        return metrics.build();
    }

    /** The same knowledge component production updates: the grammar point, else the skill. */
    static String knowledgeKey(EloAnswer answer) {
        return answer.studentId() + (answer.grammarCode() != null
                ? ":GRAMMAR_POINT:" + answer.grammarCode() : ":SKILL:" + answer.skill());
    }

    private static double anchor(List<Double> anchors, Integer level) {
        return anchors.get(level == null ? DEFAULT_LEVEL : level);
    }
}
