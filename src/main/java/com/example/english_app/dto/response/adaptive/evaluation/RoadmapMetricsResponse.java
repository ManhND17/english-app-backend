package com.example.english_app.dto.response.adaptive.evaluation;

import java.time.LocalDate;
import java.util.List;

/**
 * How learners move through the 7-day stages: per day number of a stage, per stage and at the stage checkpoints.
 * Percentages are of the started days; averages are in calendar days, the first and the finishing day both counted.
 */
public record RoadmapMetricsResponse(LocalDate from, LocalDate to, int stallDays, List<Day> days, Stages stages,
                                     Checkpoints checkpoints) {

    public record Day(int dayNumber, long started, long finished, Double finishedPct, Double finishedSameDayPct,
                      long stalled, Double avgCalendarDays) {
    }

    public record Stages(long completed, Double avgCalendarDays, Double medianCalendarDays) {
    }

    public record Checkpoints(long attempts, long passed, long stages, Double passedPct, Double avgScorePercent) {
    }
}
