package com.example.english_app.service.adaptive.evaluation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Quality of predicted probabilities of a right answer. Log-loss and RMSE: lower is better; AUC: how well right and
 * wrong answers are told apart, 0.5 is chance, higher is better; null when the test part has only one outcome.
 */
public record Metrics(int answers, Double logLoss, Double rmse, Double auc, Double accuracy) {

    /** Keeps log-loss finite when a model is certain and wrong. */
    private static final double EPSILON = 1e-6;

    public static final class Builder {

        private final List<double[]> predictions = new ArrayList<>();

        public void add(double probability, boolean correct) {
            predictions.add(new double[] {probability, correct ? 1 : 0});
        }

        public Metrics build() {
            int n = predictions.size();
            if (n == 0) {
                return new Metrics(0, null, null, null, null);
            }
            double logLoss = 0;
            double squared = 0;
            int hits = 0;
            for (double[] prediction : predictions) {
                double p = Math.min(1 - EPSILON, Math.max(EPSILON, prediction[0]));
                double y = prediction[1];
                logLoss -= y * Math.log(p) + (1 - y) * Math.log(1 - p);
                squared += (p - y) * (p - y);
                hits += (p >= 0.5) == (y == 1) ? 1 : 0;
            }
            return new Metrics(n, logLoss / n, Math.sqrt(squared / n), auc(), (double) hits / n);
        }

        /** Mann–Whitney: share of (right, wrong) pairs where the right answer got the higher probability. */
        private Double auc() {
            List<double[]> sorted = new ArrayList<>(predictions);
            sorted.sort(Comparator.comparingDouble(prediction -> prediction[0]));
            long positives = sorted.stream().filter(prediction -> prediction[1] == 1).count();
            long negatives = sorted.size() - positives;
            if (positives == 0 || negatives == 0) {
                return null;
            }
            double rankSum = 0;
            int i = 0;
            while (i < sorted.size()) {
                int j = i;
                while (j + 1 < sorted.size() && sorted.get(j + 1)[0] == sorted.get(i)[0]) j++;
                double averageRank = (i + j) / 2.0 + 1;
                for (int k = i; k <= j; k++) {
                    if (sorted.get(k)[1] == 1) rankSum += averageRank;
                }
                i = j + 1;
            }
            return (rankSum - positives * (positives + 1) / 2.0) / ((double) positives * negatives);
        }
    }
}
