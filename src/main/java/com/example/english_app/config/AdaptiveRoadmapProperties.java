package com.example.english_app.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;

@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "adaptive.roadmap")
public class AdaptiveRoadmapProperties {

    @Min(1)
    @Max(12)
    private int ipaMaxPerModule = 12;

    /** Longest roadmap: one week per topic, so at most this many topics are picked. Fewer topics, fewer weeks. */
    @Min(1)
    @Max(52)
    private int maxWeeks = 12;

    /** Minutes one item of each module type takes: balances the 7 days of a stage and sizes Today Plan items. */
    @Valid
    private Minutes minutes = new Minutes();

    /** A roadmap word counts as learned after this many right answers (review or mini-game). */
    @Min(1)
    private int minCorrectAnswers = 1;

    /** A roadmap phoneme counts as learned after one practice scoring at least this (0-100). */
    @Min(0)
    @Max(100)
    private int minPronunciationScore = 60;

    /**
     * Earlier calendar days the learner worked on a roadmap day without finishing it; from then on Today Plan also
     * gives the next day, so one hard lesson cannot hold the whole stage.
     */
    @Min(1)
    private int stallDays = 2;

    @Valid
    private Checkpoint checkpoint = new Checkpoint();

    public double minutesPerItem(String moduleType) {
        return switch (moduleType) {
            case "VOCABULARY" -> minutes.word;
            case "IPA_PRONUNCIATION" -> minutes.phoneme;
            case "SPEAKING" -> minutes.scenario;
            case "READING" -> minutes.reading;
            case "LISTENING" -> minutes.listening;
            case "GRAMMAR" -> minutes.grammar;
            default -> minutes.other;
        };
    }

    @Getter
    @Setter
    public static class Minutes {

        @DecimalMin("0.1")
        private double word = 0.5;

        @DecimalMin("0.1")
        private double phoneme = 1.5;

        @DecimalMin("0.1")
        private double scenario = 8;

        @DecimalMin("0.1")
        private double reading = 10;

        @DecimalMin("0.1")
        private double listening = 10;

        @DecimalMin("0.1")
        private double grammar = 7;

        @DecimalMin("0.1")
        private double other = 5;
    }

    @Getter
    @Setter
    public static class Checkpoint {

        /** Off: stages unlock as soon as the previous one is done, as before. */
        private boolean enabled = true;

        @Min(4)
        @Max(30)
        private int questions = 10;

        @Min(1)
        @Max(100)
        private int passPercent = 70;

        /** Minutes Today Plan estimates for the checkpoint. */
        @Min(1)
        private int estimatedMinutes = 5;

        /**
         * Stages finished before this time (the release of checkpoints) need none, so learners already in the next
         * stage are not locked out; null asks every stage for one.
         */
        private LocalDateTime requiredFrom;
    }
}
