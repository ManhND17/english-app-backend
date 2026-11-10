package com.example.english_app.service.classroom;

import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.classroom.EnrollmentEligibilityService.EnrollmentFacts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure-logic tests of {@link EnrollmentEligibilityService#evaluate}: every branch and the check order. */
class EnrollmentVerdictTest {

    private final LocalDate today = LocalDate.of(2026, 11, 10);
    private EnrollmentEligibilityService service;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new EnrollmentEligibilityService(null, null, null, null, null, new ClassroomProperties());
        course = Course.builder().id(1L).requiredPlan(PlanName.PREMIUM).status(CourseStatus.ENROLLING)
                .maxStudents((short) 5).isActive(true).startDate(today.plusDays(7)).endDate(today.plusDays(60)).build();
    }

    private static EnrollmentFacts facts(boolean plan, long active, boolean member, boolean open, long openCount) {
        return new EnrollmentFacts(plan, active, member, open, openCount);
    }

    @Test
    void allowsWhenEverythingIsFine() {
        assertThat(service.evaluate(course, today, facts(true, 4, false, false, 0)).canRequest()).isTrue();
    }

    @Test
    void blocksInTheDocumentedOrder() {
        // Plan beats everything, so a BASIC student sees "upgrade" even on a full or closed course.
        course.setIsActive(false);
        assertThat(service.evaluate(course, today, facts(false, 5, true, true, 9)).blocker())
                .isEqualTo(ErrorCode.COURSE_PLAN_REQUIRED);
        assertThat(service.evaluate(course, today, facts(true, 5, true, true, 9)).blocker())
                .isEqualTo(ErrorCode.COURSE_CLOSED);
        course.setIsActive(true);
        assertThat(service.evaluate(course, today, facts(true, 5, true, true, 9)).blocker())
                .isEqualTo(ErrorCode.COURSE_FULL);
        assertThat(service.evaluate(course, today, facts(true, 4, true, true, 9)).blocker())
                .isEqualTo(ErrorCode.ALREADY_ENROLLED);
        assertThat(service.evaluate(course, today, facts(true, 4, false, true, 9)).blocker())
                .isEqualTo(ErrorCode.ENROLLMENT_REQUEST_EXISTS);
        assertThat(service.evaluate(course, today, facts(true, 4, false, false, 3)).blocker())
                .isEqualTo(ErrorCode.TOO_MANY_ENROLLMENT_REQUESTS);
    }

    @Test
    void fullBoundaryIsInclusiveOfMaxStudents() {
        assertThat(service.evaluate(course, today, facts(true, 4, false, false, 0)).canRequest()).isTrue();
        assertThat(service.evaluate(course, today, facts(true, 5, false, false, 0)).blocker())
                .isEqualTo(ErrorCode.COURSE_FULL);
    }

    @Test
    void pendingLimitBoundaryUsesConfiguredMaxPending() {
        int max = new ClassroomProperties().getEnrollment().getMaxPending();
        assertThat(service.evaluate(course, today, facts(true, 0, false, false, max - 1)).canRequest()).isTrue();
        assertThat(service.evaluate(course, today, facts(true, 0, false, false, max)).blocker())
                .isEqualTo(ErrorCode.TOO_MANY_ENROLLMENT_REQUESTS);
    }

    @Test
    void draftAndEndedCoursesAreClosed() {
        course.setStatus(CourseStatus.DRAFT);
        assertThat(service.evaluate(course, today, facts(true, 0, false, false, 0)).blocker())
                .isEqualTo(ErrorCode.COURSE_CLOSED);
        course.setStatus(CourseStatus.ENDED);
        assertThat(service.evaluate(course, today, facts(true, 0, false, false, 0)).blocker())
                .isEqualTo(ErrorCode.COURSE_CLOSED);
    }
}
