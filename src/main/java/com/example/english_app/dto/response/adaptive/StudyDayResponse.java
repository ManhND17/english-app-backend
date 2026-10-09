package com.example.english_app.dto.response.adaptive;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDate;

/** Study time of one day; minutes are whole minutes (seconds / 60, rounded down). */
@Value
@Builder
public class StudyDayResponse {
    LocalDate date;
    int measuredMinutes;
    int estimatedMinutes;
    int totalMinutes;
    int activityCount;
}
