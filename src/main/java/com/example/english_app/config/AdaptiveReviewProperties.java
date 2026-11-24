package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Vocabulary review sessions graded by the server, and word levels (adaptive v2 §2). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "adaptive.review")
public class AdaptiveReviewProperties {

    @Min(1)
    @Max(20)
    private int sessionWords = 12;

    @Min(1)
    private int sessionTtlHours = 2;

    /** Below this recall a word gets three exercises with hints. */
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private double lowRecall = 0.5;

    /** From this recall a word gets one or two typed exercises without hints. */
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private double highRecall = 0.8;

    /** Slower than this times the learner's usual time on the exercise type: Hard. */
    @DecimalMin("1.0")
    private double slowFactor = 2.0;

    /** Faster than this times the usual time on a typed exercise: Easy. */
    @DecimalMin("0.1")
    @DecimalMax("1.0")
    private double fastFactor = 0.7;

    @Min(1)
    private int minAnswersForTiming = 10;

    @Min(1)
    private int learningStabilityDays = 3;

    @Min(1)
    private int masteredStabilityDays = 21;

    @Min(1)
    private int proficientStabilityDays = 90;

    /** Typed answers count towards MASTERED only when this many days apart. */
    @Min(1)
    private int masteredSpacingDays = 7;

    @Min(1)
    private int requiredTypedCorrect = 2;

    @Min(1)
    private int requiredUsageCorrect = 2;

    @Min(0)
    private int recognitionXp = 1;

    @Min(0)
    private int recallXp = 2;

    @Min(0)
    private int productionXp = 4;

    @Min(0)
    private int masteredBonusXp = 10;

    @Min(0)
    private int proficientBonusXp = 20;
}
