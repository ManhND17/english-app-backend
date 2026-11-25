package com.example.english_app.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Adaptive placement and final test (adaptive testing v2). A session keeps the model it was created with, so this
 * flag only changes new sessions; STAIRCASE is the previous ±1 CEFR level rule, kept for rollback.
 */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "assessment.cat")
public class AdaptiveAssessmentProperties {

    public enum Model {
        STAIRCASE,
        BAYES_1PL
    }

    /** Version recorded on the sessions of the Bayesian model; change it when the model or its prior changes. */
    public static final String BAYES_VERSION = "BAYES_1PL_V1";
    public static final String STAIRCASE_VERSION = "STAIRCASE";

    @NotNull
    private Model model = Model.BAYES_1PL;

    /** Prior of every skill, on the Elo scale (A2 = 950). */
    private double priorMean = 950;

    @DecimalMin("1.0")
    private double priorSd = 300;

    /** Ability grid: 221 points from 300 to 2060, step 8. */
    private double gridMin = 300;

    private double gridMax = 2060;

    @DecimalMin("1.0")
    private double gridStep = 8;

    /** More posterior mass than this on the grid's two ends is logged: the grid may be too narrow. */
    @DecimalMin("0.0")
    private double boundaryWarnMass = 0.01;

    public String version() {
        return model == Model.BAYES_1PL ? BAYES_VERSION : STAIRCASE_VERSION;
    }
}
