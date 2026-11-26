package com.example.english_app.service.tutor.port;

import com.example.english_app.entity.enums.PlanName;

/** The AI tutor question limit a student's current plan gives. */
public interface TutorPlanPort {

    /**
     * @param dailyLimit questions per day; {@code null} = unlimited
     * @param upgradeTo the lowest higher plan that raises the limit; {@code null} when none does
     */
    record StudentQuota(PlanName plan, Integer dailyLimit, PlanName upgradeTo) {
    }

    StudentQuota studentQuota(long userId);
}
