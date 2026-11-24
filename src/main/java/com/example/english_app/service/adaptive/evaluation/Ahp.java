package com.example.english_app.service.adaptive.evaluation;

import java.util.ArrayList;
import java.util.List;

/**
 * Analytic Hierarchy Process (Saaty, 1980): weights of criteria from pairwise comparison matrices on the 1–9 scale.
 * Judges are combined by the element-wise geometric mean, the weights are the principal eigenvector, and the
 * judgement is accepted only when the consistency ratio is below 0.1.
 */
public final class Ahp {

    /** Saaty's random consistency index by matrix size (index = n). */
    private static final double[] RANDOM_INDEX = {0, 0, 0, 0.58, 0.90, 1.12, 1.24, 1.32, 1.41, 1.45, 1.49};
    public static final double MAX_CONSISTENCY_RATIO = 0.1;
    /** How far a_ij × a_ji may be from 1 when judges round reciprocals such as 1/3 to 0.33. */
    private static final double RECIPROCAL_TOLERANCE = 0.05;
    private static final int POWER_ITERATIONS = 200;

    private Ahp() {
    }

    public record Result(double[] weights, double lambdaMax, double consistencyIndex, double consistencyRatio,
                         List<Double> judgeConsistencyRatios) {

        public boolean consistent() {
            return consistencyRatio < MAX_CONSISTENCY_RATIO;
        }
    }

    public static Result compute(List<double[][]> matrices, int size) {
        if (matrices.isEmpty()) {
            throw new IllegalArgumentException("At least one comparison matrix is needed");
        }
        List<Double> judges = new ArrayList<>();
        for (int k = 0; k < matrices.size(); k++) {
            validate(matrices.get(k), size, k + 1);
            judges.add(consistency(matrices.get(k), eigenvector(matrices.get(k)))[1]);
        }
        double[][] combined = geometricMean(matrices, size);
        double[] weights = eigenvector(combined);
        double[] consistency = consistency(combined, weights);
        double lambdaMax = consistency[2];
        return new Result(weights, lambdaMax, consistency[0], consistency[1], judges);
    }

    /** Positive, ones on the diagonal and reciprocal: a_ji = 1 / a_ij. */
    static void validate(double[][] matrix, int size, int judge) {
        if (matrix.length != size) {
            throw new IllegalArgumentException("Matrix of judge %d must be %d x %d".formatted(judge, size, size));
        }
        for (int i = 0; i < size; i++) {
            if (matrix[i].length != size) {
                throw new IllegalArgumentException("Matrix of judge %d must be %d x %d".formatted(judge, size, size));
            }
            for (int j = 0; j < size; j++) {
                double value = matrix[i][j];
                if (!(value > 0) || value > 9.0001 || value < 1 / 9.0001) {
                    throw new IllegalArgumentException("Judge %d: values must be on the 1/9–9 scale".formatted(judge));
                }
                if (i == j && Math.abs(value - 1) > 1e-9) {
                    throw new IllegalArgumentException("Judge %d: the diagonal must be 1".formatted(judge));
                }
                if (Math.abs(value * matrix[j][i] - 1) > RECIPROCAL_TOLERANCE) {
                    throw new IllegalArgumentException(
                            "Judge %d: a[%d][%d] must be 1 / a[%d][%d]".formatted(judge, j + 1, i + 1, i + 1, j + 1));
                }
            }
        }
    }

    static double[][] geometricMean(List<double[][]> matrices, int size) {
        double[][] combined = new double[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                double logSum = 0;
                for (double[][] matrix : matrices) logSum += Math.log(matrix[i][j]);
                combined[i][j] = Math.exp(logSum / matrices.size());
            }
        }
        return combined;
    }

    /** Principal eigenvector by power iteration, normalised to sum 1. */
    static double[] eigenvector(double[][] matrix) {
        int n = matrix.length;
        double[] vector = new double[n];
        java.util.Arrays.fill(vector, 1.0 / n);
        for (int iteration = 0; iteration < POWER_ITERATIONS; iteration++) {
            double[] next = multiply(matrix, vector);
            double sum = 0;
            for (double value : next) sum += value;
            for (int i = 0; i < n; i++) next[i] /= sum;
            vector = next;
        }
        return vector;
    }

    /** {consistency index, consistency ratio, lambda max}. */
    private static double[] consistency(double[][] matrix, double[] weights) {
        int n = matrix.length;
        double[] product = multiply(matrix, weights);
        double lambda = 0;
        for (int i = 0; i < n; i++) lambda += product[i] / weights[i];
        lambda /= n;
        double ci = n <= 1 ? 0 : (lambda - n) / (n - 1);
        double ri = n < RANDOM_INDEX.length ? RANDOM_INDEX[n] : RANDOM_INDEX[RANDOM_INDEX.length - 1];
        return new double[] {ci, ri == 0 ? 0 : ci / ri, lambda};
    }

    private static double[] multiply(double[][] matrix, double[] vector) {
        double[] result = new double[vector.length];
        for (int i = 0; i < matrix.length; i++) {
            for (int j = 0; j < vector.length; j++) result[i] += matrix[i][j] * vector[j];
        }
        return result;
    }
}
