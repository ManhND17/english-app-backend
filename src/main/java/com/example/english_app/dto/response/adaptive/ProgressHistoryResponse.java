package com.example.english_app.dto.response.adaptive;

import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Value
@Builder
public class ProgressHistoryResponse {
    String range;
    String timezone;
    /** One entry per day, oldest first, the last one is today. */
    List<Day> days;

    /**
     * A day without study has {@code studied = false}, zero time and the mastery of the latest earlier day;
     * mastery is null before the first snapshot.
     */
    public record Day(
            LocalDate date,
            boolean studied,
            int totalMinutes,
            int activityCount,
            BigDecimal overallMastery,
            Map<String, BigDecimal> skills) {
    }
}
