package com.example.english_app.dto.response.adaptive;

import java.math.BigDecimal;

/** A milestone not reached yet and how close the student is to it (F7). */
public record UpcomingMilestoneResponse(
        String type,
        String key,
        BigDecimal current,
        BigDecimal target,
        BigDecimal progressPercent) {
}
