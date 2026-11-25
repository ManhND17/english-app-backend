package com.example.english_app.service.assessment.cat;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToLongFunction;

/**
 * Bayesian computerized adaptive test on a grid of abilities (adaptive testing v2): IRT 1PL on the Elo scale,
 * P(θ, b) = 1 / (1 + 10^((b − θ)/400)); posterior updated answer by answer; EAP estimate with its SD; next item by
 * minimum expected posterior variance (MEPV). Pure functions; the posterior is rebuilt from the answers each time.
 */
public final class BayesCat {

    /** Probabilities are kept away from 0 and 1 so a surprising answer never empties the posterior. */
    private static final double EPSILON = 1e-9;

    private final double[] grid;
    private final double[] prior;

    public BayesCat(double gridMin, double gridMax, double gridStep, double priorMean, double priorSd) {
        if (!(gridStep > 0) || !(gridMax > gridMin) || !(priorSd > 0)) {
            throw new IllegalArgumentException("Invalid CAT grid or prior");
        }
        int points = (int) Math.floor((gridMax - gridMin) / gridStep + 1e-9) + 1;
        grid = new double[points];
        prior = new double[points];
        for (int i = 0; i < points; i++) {
            grid[i] = gridMin + i * gridStep;
            prior[i] = Math.exp(-0.5 * Math.pow((grid[i] - priorMean) / priorSd, 2));
        }
        normalize(prior);
    }

    /** One scored answer: the item's difficulty and whether it was right. */
    public record Response(double difficulty, boolean correct) {
    }

    /**
     * @param boundaryMass probability on the two outermost grid points: a large value means the grid is too narrow
     */
    public record Estimate(double ability, double sd, double boundaryMass) {
    }

    public static double probability(double ability, double difficulty) {
        return 1 / (1 + Math.pow(10, (difficulty - ability) / 400));
    }

    public double[] grid() {
        return grid.clone();
    }

    public double[] prior() {
        return prior.clone();
    }

    public double[] posterior(List<Response> responses) {
        double[] weights = prior();
        for (Response response : responses) {
            update(weights, response.difficulty(), response.correct());
        }
        return weights;
    }

    /** w'[j] ∝ w[j] × P[j]^y × (1 − P[j])^(1 − y), normalised in place. */
    public void update(double[] weights, double difficulty, boolean correct) {
        for (int j = 0; j < grid.length; j++) {
            double p = clamp(probability(grid[j], difficulty));
            weights[j] *= correct ? p : 1 - p;
        }
        normalize(weights);
    }

    public Estimate estimate(double[] weights) {
        double mean = 0;
        for (int j = 0; j < grid.length; j++) mean += weights[j] * grid[j];
        double variance = 0;
        for (int j = 0; j < grid.length; j++) variance += weights[j] * (grid[j] - mean) * (grid[j] - mean);
        double boundary = weights[0] + weights[grid.length - 1];
        return new Estimate(mean, Math.sqrt(Math.max(0, variance)), boundary);
    }

    /** J = q × Var(posterior | right) + (1 − q) × Var(posterior | wrong), q the predicted chance of a right answer. */
    public double expectedPosteriorVariance(double[] weights, double difficulty) {
        double q = 0;
        double[] right = new double[grid.length];
        double[] wrong = new double[grid.length];
        for (int j = 0; j < grid.length; j++) {
            double p = clamp(probability(grid[j], difficulty));
            q += weights[j] * p;
            right[j] = weights[j] * p;
            wrong[j] = weights[j] * (1 - p);
        }
        normalize(right);
        normalize(wrong);
        return q * variance(right) + (1 - q) * variance(wrong);
    }

    /**
     * The candidate with the smallest J; ties (within 1e-9) go to the difficulty closest to the current estimate,
     * then to the smaller stable key, so the same answers always give the same next item.
     */
    public <T> Optional<T> choose(double[] weights, List<T> candidates, ToDoubleOf<T> difficulty, ToLongFunction<T> key) {
        if (candidates.isEmpty()) return Optional.empty();
        double ability = estimate(weights).ability();
        record Scored<T>(T item, double j, double distance, long key) {
        }
        return candidates.stream()
                .map(item -> {
                    double b = difficulty.apply(item);
                    return new Scored<>(item, Math.round(expectedPosteriorVariance(weights, b) * 1e6) / 1e6,
                            Math.abs(b - ability), key.applyAsLong(item));
                })
                .min(Comparator.comparingDouble((Scored<T> s) -> s.j())
                        .thenComparingDouble(Scored::distance)
                        .thenComparingLong(Scored::key))
                .map(Scored::item);
    }

    /**
     * Posterior mass in each CEFR band; band edges are halfway between consecutive anchors (A1 … C2), the outer
     * bands open-ended.
     */
    public double[] bandProbabilities(double[] weights, List<Double> anchors) {
        double[] bands = new double[anchors.size()];
        for (int j = 0; j < grid.length; j++) bands[band(grid[j], anchors)] += weights[j];
        return bands;
    }

    /** The CEFR band (index into the anchors) a point ability falls in. */
    public static int band(double ability, List<Double> anchors) {
        for (int i = 0; i < anchors.size() - 1; i++) {
            if (ability < (anchors.get(i) + anchors.get(i + 1)) / 2) return i;
        }
        return anchors.size() - 1;
    }

    @FunctionalInterface
    public interface ToDoubleOf<T> {
        double apply(T item);
    }

    private double variance(double[] weights) {
        return Math.pow(estimate(weights).sd(), 2);
    }

    private static double clamp(double p) {
        return Math.min(1 - EPSILON, Math.max(EPSILON, p));
    }

    /** Divides by the sum; a non-finite or empty sum (should not happen with clamped probabilities) is an error. */
    private static void normalize(double[] weights) {
        double sum = Arrays.stream(weights).sum();
        if (!(sum > 0) || Double.isInfinite(sum) || Double.isNaN(sum)) {
            throw new IllegalStateException("CAT posterior cannot be normalised");
        }
        for (int i = 0; i < weights.length; i++) weights[i] /= sum;
    }
}
