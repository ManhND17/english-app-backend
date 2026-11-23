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
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.service.notification.NotificationOutboxService;
import java.time.LocalDate;
import java.util.List;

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
    private final NotificationOutboxService notificationOutboxService;

    @Value("${classroom.plan-expiry.grace:PT24H}")
    private Duration grace;

    @Transactional
    public int removeStudentsWithoutPlan() {
        LocalDateTime coveredSince = LocalDateTime.now().minus(grace);
        int removed = 0;
        for (PlanName required : PlanName.values()) {
            if (required != PlanName.BASIC) {
                List<PlanName> covering = PlanAccessService.plansCovering(required);
                List<CourseStudent> leaving = courseStudentRepository.findActiveWithoutPlan(required, covering, coveredSince);
                // updatedAt from the app clock: CURRENT_TIMESTAMP follows the DB session time zone (may be UTC).
                removed += courseStudentRepository.deactivateWithoutPlan(required, covering, coveredSince,
                        LocalDateTime.now());
                leaving.forEach(this::notifyRemoved);
            }
        }
        if (removed > 0) {
            log.info("Removed {} student(s) from courses their plan no longer covers", removed);
        }
        return removed;
    }

    private void notifyRemoved(CourseStudent enrollment) {
        notificationOutboxService.enqueue(enrollment.getStudent().getId(), NotificationType.SYSTEM,
                "Tạm rời khóa học " + enrollment.getCourse().getName(),
                "Gói hiện tại của bạn không còn bao gồm khóa học " + enrollment.getCourse().getName()
                        + ". Gia hạn hoặc nâng cấp gói để tiếp tục học.",
                "class-plan-expired:" + enrollment.getId() + ":" + LocalDate.now(),
                NotificationOutboxService.target("SUBSCRIPTION"));
    }
}
