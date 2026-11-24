package com.example.english_app.config;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Rules of the reading, listening and grammar exercises (docs/skill_practice/skill_practice_design.md §12). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "practice")
public class SkillPracticeProperties {

    /** Longest attempt counted as study time; slower attempts are still graded. */
    @Min(60)
    private int maxAttemptSeconds = 1800;

    /** Attempts left open this long are deleted by the daily cleanup. */
    @Min(1)
    private int openAttemptTtlHours = 24;

    /** Submitting the same exercise again within this window counts as a repeat (lower evidence weight). */
    @Min(1)
    private int repeatWindowHours = 24;

    /** Listening: plays allowed before the attempt weighs less; shown to the app. */
    @Min(1)
    private int maxListens = 2;
}
