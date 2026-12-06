package com.example.english_app.dto.response.roadmap;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

/**
 * How long the learner has been on the current day of the roadmap.
 *
 * @param since        first date Today Plan offered this day; null before it was ever offered
 * @param calendarDays days from {@code since} to today, both counted
 * @param workedDays   earlier dates on which the learner did some of it without finishing
 * @param stalled      worked on it on at least {@code adaptive.roadmap.stall-days} earlier dates
 */
public record RoadmapDayStatus(
        int week,
        int day,
        LocalDate since,
        int calendarDays,
        int workedDays,
        @JsonProperty("isStalled") boolean stalled) {
}
