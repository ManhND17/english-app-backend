package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMin;

/** One-dimensional Kalman filter of pronunciation and speaking mastery (adaptive v2 §3.3); scores are 0–100. */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "adaptive.kalman")
public class AdaptiveKalmanProperties {

    /** Variance of a new learner's mastery (a standard deviation of 20 points). */
    @DecimalMin("1.0")
    private double initialVariance = 400;

    /** How much the mastery can drift per day without practice. */
    @DecimalMin("0.0")
    private double processNoisePerDay = 1.0;

    /** Variance of one pronunciation score around the learner's mastery. */
    @DecimalMin("1.0")
    private double pronunciationNoise = 100;

    /** Variance of one speaking session score around the learner's mastery. */
    @DecimalMin("1.0")
    private double speakingNoise = 144;
}
