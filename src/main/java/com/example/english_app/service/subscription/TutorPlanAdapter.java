package com.example.english_app.service.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.service.tutor.port.TutorPlanPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class TutorPlanAdapter implements TutorPlanPort {

    private final PlanAccessService planAccess;
    private final AiPlanLimits planLimits;

    @Override
    @Transactional(readOnly = true)
    public StudentQuota studentQuota(long userId) {
        PlanName plan = planAccess.currentPlan(userId);
        return new StudentQuota(plan, planLimits.ofPlan(plan).tutorDailyLimit(),
                planLimits.upgradeFor(plan, AiPlanLimits.Limits::tutorDailyLimit));
    }
}
