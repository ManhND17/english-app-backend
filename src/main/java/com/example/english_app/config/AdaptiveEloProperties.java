package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Elo ability of learners and difficulty of questions (adaptive v2 §3.2). The update factor shrinks with the number
 * of answers: K(n) = alpha / (1 + beta × n), in Elo points (one logit ≈ 174 points).
 */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "adaptive.elo")
public class AdaptiveEloProperties {

    @DecimalMin("1.0")
    private double studentAlpha = 174;

    @DecimalMin("0.0")
    private double studentBeta = 0.05;

    @DecimalMin("1.0")
    private double itemAlpha = 87;

    @DecimalMin("0.0")
    private double itemBeta = 0.05;

    /** Starting rating of a question or a learner at each CEFR level, A1 to C2. */
    @Size(min = 6, max = 6)
    private List<Double> cefrAnchors = List.of(800.0, 950.0, 1100.0, 1250.0, 1400.0, 1550.0);
}
