package com.example.english_app.service.classroom;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Removes students from courses their plan no longer covers, once a day (ClassPlanExpiryJob): the enrollment turns
 * INACTIVE and only a teacher or admin can re-activate it (CourseStudentService). A lapsed plan keeps the seat for
 * the grace period, so renewing in time, or a store renewal that arrives late, does not lose it; course content is
 * closed meanwhile (CourseAccessService.requireActiveStudent).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClassPlanExpiryService {

    private final CourseStudentRepository courseStudentRepository;

    @Value("${classroom.plan-expiry.grace:PT24H}")
    private Duration grace;

    @Transactional
    public int removeStudentsWithoutPlan() {
        LocalDateTime coveredSince = LocalDateTime.now().minus(grace);
        int removed = 0;
        for (PlanName required : PlanName.values()) {
            if (required != PlanName.BASIC) {
                removed += courseStudentRepository.deactivateWithoutPlan(
                        required, PlanAccessService.plansCovering(required), coveredSince);
            }
        }
        if (removed > 0) {
            log.info("Removed {} student(s) from courses their plan no longer covers", removed);
        }
        return removed;
    }
}
