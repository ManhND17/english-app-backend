package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.PlanName;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AiUsageResponse {
    private PlanName plan;
    /** AI requests allowed per day; {@code null} = unlimited. */
    private Integer dailyLimit;
    private int usedToday;
    /** {@code null} = unlimited. */
    private Integer remainingToday;
    private long customScenarioCount;
    private int customScenarioLimit;
    /** Learner turns allowed in one session of a learner-created scenario. */
    private int customSessionTurnLimit;
}
