package com.example.english_app.service.adaptive.model;

/**
 * One-dimensional Kalman filter of a mastery between 0 and 100 (Kalman, 1960): the gain G = v / (v + r) is large
 * while the estimate is uncertain and small once it is settled; noisier score sources move it less.
 */
public final class Kalman {

    private Kalman() {
    }

    public record Estimate(double mean, double variance) {
    }

    /** Uncertainty grows with the days since the last observation (learning or forgetting in between). */
    public static Estimate predict(Estimate estimate, double processNoisePerDay, double elapsedDays) {
        return new Estimate(estimate.mean(), estimate.variance() + processNoisePerDay * Math.max(0, elapsedDays));
    }

    public static Estimate update(Estimate estimate, double observation, double measurementNoise) {
        double gain = estimate.variance() / (estimate.variance() + measurementNoise);
        double mean = estimate.mean() + gain * (observation - estimate.mean());
        return new Estimate(Math.min(100, Math.max(0, mean)), (1 - gain) * estimate.variance());
    }
}
