package com.example.english_app.config;

import jakarta.validation.Valid;
import com.example.english_app.entity.enums.TodayPlanItemType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.EnumMap;
import java.util.Map;

@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "adaptive.recommendation")
public class AdaptiveRecommendationProperties {

    @NotBlank
    private String rulesVersion = "2026-12-05.1";

    @Min(5)
    @Max(120)
    private int defaultBudgetMinutes = 15;

    @Min(0)
    @Max(100)
    private int weakPhonemeThreshold = 60;

    @Min(1)
    private int assignmentHorizonDays = 3;

    /** Weak phonemes suggested per day (design §6.1). */
    @Min(1)
    private int maxWeakPhonemes = 3;

    /** A weak phoneme practiced within this many minutes is not suggested again yet (freshness). */
    @Min(0)
    private int recentPracticeMinutes = 120;

    /** A stored plan older than this is rebuilt even without a learning event (e.g. syllabus edits). */
    @Min(1)
    private int refreshAfterMinutes = 30;

    /** Overdue assignments shown per day (P0, most recently overdue first); the rest wait for later days. */
    @Min(0)
    private int maxOverdueAssignments = 2;

    /** New words of this week's course syllabus suggested per course per day. */
    @Min(1)
    private int courseSyllabusWords = 10;

    /** Daily share of the current roadmap module: a module is spread over several days instead of one. */
    @Min(1)
    private int roadmapDailyWords = 10;

    @Min(1)
    private int roadmapDailyPhonemes = 4;

    @Min(1)
    private int roadmapDailyScenarios = 1;

    @DecimalMin("0.1")
    private double roadmapMinutesPerWord = 0.5;

    @DecimalMin("0.1")
    private double roadmapMinutesPerPhoneme = 1.5;

    /** Probability of a right answer at which practice teaches most (Wilson et al., 2019). */
    @DecimalMin("0.5")
    @DecimalMax("1.0")
    private double targetCorrect = 0.85;

    /** Width of the fit curve: an activity predicted at 70% or 100% right still keeps about 0.6 of its value. */
    @DecimalMin("0.01")
    private double fitWidth = 0.15;

    /** The same knowledge component practised this recently is worth less (spacing = hours / this, at most 1). */
    @DecimalMin("1.0")
    private double spacingHours = 24;

    /**
     * Each item of a skill already in the plan multiplies the value of the next item of that skill by this: 1 keeps
     * the pure value order, lower spreads the plan over more skills.
     */
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private double diversityFactor = 0.7;

    /** An assignment due within this many hours gains priority, the closer the more. */
    @DecimalMin("1.0")
    private double deadlineHours = 72;

    /**
     * Priority weights relative to filling the learner's gap (need). Until teachers' AHP judgements are in, all four
     * criteria count the same, which makes each weight 1.
     */
    @Valid
    private Priority priority = new Priority();

    /** Learning gain per activity type, measured from the recommendation log; a missing type counts as 1. */
    private Map<TodayPlanItemType, Double> effect = new EnumMap<>(TodayPlanItemType.class);

    @Getter
    @Setter
    public static class Priority {

        @DecimalMin("0.0")
        private double goal = 1.0;

        @DecimalMin("0.0")
        private double roadmap = 1.0;

        @DecimalMin("0.0")
        private double deadline = 1.0;
    }
}
