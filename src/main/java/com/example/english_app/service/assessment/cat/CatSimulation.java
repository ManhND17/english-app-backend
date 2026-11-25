package com.example.english_app.service.assessment.cat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Simulated learners with a known true ability take the same number of questions from the same bank under the
 * staircase rule and the Bayesian model (adaptive testing v2 §5, step 6). Deterministic for a seed. The responses can
 * break the 1PL assumption on purpose: a guessing floor and difficulty labels off by random noise.
 */
public final class CatSimulation {

    private CatSimulation() {
    }

    /** A bank question: the difficulty the test uses and its CEFR level (index into the anchors). */
    public record Item(double difficulty, int level) {
    }

    /**
     * @param guessing        floor of the chance of a right answer (0.25 for four-option questions); 0 = pure 1PL
     * @param difficultyNoise SD of the gap between a question's true difficulty and its label, in Elo points
     */
    public record Scenario(String key, String label, double guessing, double difficultyNoise) {
    }

    /** Errors in Elo points; percentages 0-100; coverage and SD only for the Bayesian model. */
    public record Metrics(double mae, double rmse, double cefrExactPct, double cefrWithinOnePct, Double coverage90Pct,
                          Double averageSd, double p95SelectionMs) {
    }

    public record Result(Scenario scenario, Metrics staircase, Metrics bayes) {
    }

    public static Result run(List<Item> bank, int itemsPerTest, int learners, long seed, Scenario scenario,
                             BayesCat cat, double priorMean, double priorSd, List<Double> anchors, int startLevel) {
        Random random = new Random(seed);
        Accumulator staircase = new Accumulator(false);
        Accumulator bayes = new Accumulator(true);
        double[] grid = cat.grid();
        for (int n = 0; n < learners; n++) {
            double ability = clamp(priorMean + random.nextGaussian() * priorSd, grid[0], grid[grid.length - 1]);
            double[] trueDifficulty = new double[bank.size()];
            for (int i = 0; i < bank.size(); i++) {
                trueDifficulty[i] = bank.get(i).difficulty() + random.nextGaussian() * scenario.difficultyNoise();
            }
            long responseSeed = random.nextLong();
            staircase.add(ability, staircase(bank, trueDifficulty, itemsPerTest, ability, scenario,
                    new Random(responseSeed), anchors, startLevel), anchors);
            bayes.add(ability, bayes(bank, trueDifficulty, itemsPerTest, ability, scenario,
                    new Random(responseSeed), cat, anchors), anchors);
        }
        return new Result(scenario, staircase.metrics(), bayes.metrics());
    }

    private record Outcome(double estimate, int level, double sd, double[] selectionMs) {
    }

    /** As production: closest level, lower first, then random; ±1 level; result capped at the hardest level seen. */
    private static Outcome staircase(List<Item> bank, double[] trueDifficulty, int count, double ability,
                                     Scenario scenario, Random random, List<Double> anchors, int startLevel) {
        int level = startLevel;
        int hardest = -1;
        Set<Integer> used = new HashSet<>();
        double[] times = new double[count];
        for (int k = 0; k < count; k++) {
            long start = System.nanoTime();
            int chosen = -1;
            double chosenKey = Double.MAX_VALUE;
            for (int i = 0; i < bank.size(); i++) {
                if (used.contains(i)) continue;
                int distance = Math.abs(bank.get(i).level() - level);
                double key = distance * 10 + (bank.get(i).level() < level ? 0 : 1) + random.nextDouble();
                if (key < chosenKey) {
                    chosenKey = key;
                    chosen = i;
                }
            }
            times[k] = (System.nanoTime() - start) / 1e6;
            if (chosen < 0) break;
            used.add(chosen);
            hardest = Math.max(hardest, bank.get(chosen).level());
            boolean correct = respond(ability, trueDifficulty[chosen], scenario, random);
            level = Math.max(0, Math.min(anchors.size() - 1, level + (correct ? 1 : -1)));
        }
        int finalLevel = hardest >= 0 ? Math.min(level, hardest) : level;
        return new Outcome(anchors.get(finalLevel), finalLevel, Double.NaN, times);
    }

    /** As production: MEPV over unused questions, EAP estimate, most probable band capped at hardest + 1. */
    private static Outcome bayes(List<Item> bank, double[] trueDifficulty, int count, double ability,
                                 Scenario scenario, Random random, BayesCat cat, List<Double> anchors) {
        double[] weights = cat.prior();
        List<Integer> unused = new ArrayList<>();
        for (int i = 0; i < bank.size(); i++) unused.add(i);
        int hardest = -1;
        double[] times = new double[count];
        for (int k = 0; k < count; k++) {
            long start = System.nanoTime();
            Integer chosen = cat.choose(weights, unused, i -> bank.get(i).difficulty(), i -> i).orElse(null);
            times[k] = (System.nanoTime() - start) / 1e6;
            if (chosen == null) break;
            unused.remove(chosen);
            hardest = Math.max(hardest, bank.get(chosen).level());
            boolean correct = respond(ability, trueDifficulty[chosen], scenario, random);
            cat.update(weights, bank.get(chosen).difficulty(), correct);
        }
        BayesCat.Estimate estimate = cat.estimate(weights);
        double[] bands = cat.bandProbabilities(weights, anchors);
        int level = 0;
        for (int i = 1; i < bands.length; i++) if (bands[i] > bands[level]) level = i;
        if (hardest >= 0) level = Math.min(level, Math.min(hardest + 1, anchors.size() - 1));
        return new Outcome(estimate.ability(), level, estimate.sd(), times);
    }

    private static boolean respond(double ability, double difficulty, Scenario scenario, Random random) {
        double p = scenario.guessing() + (1 - scenario.guessing()) * BayesCat.probability(ability, difficulty);
        return random.nextDouble() < p;
    }

    private static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }

    private static final class Accumulator {

        private final boolean bayesian;
        private double absolute;
        private double squared;
        private int exact;
        private int withinOne;
        private int covered;
        private double sdSum;
        private int count;
        private final List<Double> times = new ArrayList<>();

        Accumulator(boolean bayesian) {
            this.bayesian = bayesian;
        }

        void add(double ability, Outcome outcome, List<Double> anchors) {
            double error = outcome.estimate() - ability;
            absolute += Math.abs(error);
            squared += error * error;
            int trueLevel = BayesCat.band(ability, anchors);
            exact += outcome.level() == trueLevel ? 1 : 0;
            withinOne += Math.abs(outcome.level() - trueLevel) <= 1 ? 1 : 0;
            if (bayesian) {
                covered += Math.abs(error) <= 1.645 * outcome.sd() ? 1 : 0;
                sdSum += outcome.sd();
            }
            Arrays.stream(outcome.selectionMs()).forEach(times::add);
            count++;
        }

        Metrics metrics() {
            if (count == 0) return new Metrics(0, 0, 0, 0, null, null, 0);
            List<Double> sorted = times.stream().sorted().toList();
            double p95 = sorted.isEmpty() ? 0 : sorted.get(Math.min(sorted.size() - 1, (int) Math.ceil(sorted.size() * 0.95) - 1));
            return new Metrics(round(absolute / count), round(Math.sqrt(squared / count)), round(100.0 * exact / count),
                    round(100.0 * withinOne / count), bayesian ? round(100.0 * covered / count) : null,
                    bayesian ? round(sdSum / count) : null, Math.round(p95 * 1000) / 1000.0);
        }

        private static double round(double value) {
            return Math.round(value * 10) / 10.0;
        }
    }
}
