package com.example.english_app.dto.response.roadmap;

import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Value
@Builder
public class RoadmapVersionSummaryResponse {
    int version;
    String cefrLevel;
    LocalDateTime generatedAt;
    /** Null while this roadmap is still the student's current one. */
    LocalDateTime supersededAt;
    boolean current;
    int completedModules;
    int totalModules;
    /** Done units / total units of the stored progress, 0-100. */
    BigDecimal progressPercent;
}
