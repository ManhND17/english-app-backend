package com.example.english_app.service.classroom;

import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentEligibilityServiceTest {

    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private EnrollmentRequestRepository enrollmentRequestRepository;
    @Mock private PlanAccessService planAccessService;
    @Mock private LearnerProfileRepository learnerProfileRepository;
    @Mock private OnboardingRepository onboardingRepository;

    private ClassroomProperties properties;
    private EnrollmentEligibilityService service;

    private User student;
    private Course course;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        properties = new ClassroomProperties();
        service = new EnrollmentEligibilityService(
                courseStudentRepository,
                enrollmentRequestRepository,
                planAccessService,
                learnerProfileRepository,
                onboardingRepository,
                properties);
        today = LocalDate.of(2026, 11, 8);
        student = User.builder()
                .id(10L)
                .fullName("Nguyen Van A")
                .email("a@example.com")
                .role(Role.STUDENT)
                .isActive(true)
                .build();
        course = Course.builder()
                .id(20L)
                .name("IELTS Foundation B1")
                .requiredPlan(PlanName.PREMIUM)
                .cefrTarget(CefrLevel.B1)
                .status(CourseStatus.ENROLLING)
                .maxStudents((short) 30)
                .isActive(true)
                .startDate(today.plusDays(7))
                .endDate(today.plusDays(70))
                .build();
    }

    @Test
    void basicPlanIsRejectedEvenWhenCourseRequiredPlanIsNullOrBasic() {
        course.setRequiredPlan(null);
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(false);

        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_PLAN_REQUIRED));
    }

    @Test
    void premiumStudentCannotJoinProMaxClass() {
        course.setRequiredPlan(PlanName.PRO_MAX);
        when(planAccessService.canAttend(10L, PlanName.PRO_MAX)).thenReturn(false);

        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_PLAN_REQUIRED));
    }

    @Test
    void draftEndedAndInactiveCoursesAreClosedForStudentRequests() {
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);

        course.setStatus(CourseStatus.DRAFT);
        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_CLOSED));

        course.setStatus(CourseStatus.ENDED);
        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_CLOSED));

        course.setStatus(CourseStatus.ENROLLING);
        course.setIsActive(false);
        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_CLOSED));
    }

    @Test
    void enrollmentDeadlineEnforcesExplicitCloseAtOrLateJoinWeeks() {
        course.setEnrollmentCloseAt(today);
        assertThat(service.isWithinEnrollmentDeadline(course, today)).isTrue();
        assertThat(service.isWithinEnrollmentDeadline(course, today.plusDays(1))).isFalse();

        course.setEnrollmentCloseAt(null);
        course.setStatus(CourseStatus.IN_PROGRESS);
        // Day 0 -> week 1 (allowed); Day 13 -> week 2 (allowed); Day 14 -> week 3 (closed when lateJoinWeeks = 2)
        course.setStartDate(today.minusDays(13));
        assertThat(service.isWithinEnrollmentDeadline(course, today)).isTrue();

        course.setStartDate(today.minusDays(14));
        assertThat(service.isWithinEnrollmentDeadline(course, today)).isFalse();

        course.setStartDate(today.minusDays(5));
        course.setEndDate(today.minusDays(1));
        assertThat(service.isWithinEnrollmentDeadline(course, today)).isFalse();
    }

    @Test
    void fullCourseRejectsRequestWithCourseFull() {
        course.setMaxStudents((short) 5);
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(5L);

        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_FULL));
    }

    @Test
    void activeEnrolledIsRejectedButFormerInactiveStudentCanReRequest() {
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(1L);
        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.ACTIVE).build()));

        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ALREADY_ENROLLED));

        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.INACTIVE).build()));
        when(enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(eq(20L), eq(10L), anyCollection()))
                .thenReturn(false);
        when(enrollmentRequestRepository.countByStudentIdAndStatusIn(eq(10L), anyCollection()))
                .thenReturn(0L);

        service.requireEligibleForRequest(student, course, today);
    }

    @Test
    void duplicatePendingAndMaxPendingLimitAreEnforced() {
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(0L);
        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L)).thenReturn(Optional.empty());
        when(enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(eq(20L), eq(10L), anyCollection()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ENROLLMENT_REQUEST_EXISTS));

        when(enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(eq(20L), eq(10L), anyCollection()))
                .thenReturn(false);
        when(enrollmentRequestRepository.countByStudentIdAndStatusIn(eq(10L), anyCollection()))
                .thenReturn(3L);

        assertThatThrownBy(() -> service.requireEligibleForRequest(student, course, today))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_ENROLLMENT_REQUESTS));
    }

    @Test
    void cefrMatchingAllowsPlusMinusOneLevelAndNullValues() {
        assertThat(service.matchesCefrRange(CefrLevel.B1, CefrLevel.A2)).isTrue();
        assertThat(service.matchesCefrRange(CefrLevel.B1, CefrLevel.B1)).isTrue();
        assertThat(service.matchesCefrRange(CefrLevel.B1, CefrLevel.B2)).isTrue();
        assertThat(service.matchesCefrRange(CefrLevel.B1, CefrLevel.A1)).isFalse();
        assertThat(service.matchesCefrRange(CefrLevel.B1, CefrLevel.C1)).isFalse();
        assertThat(service.matchesCefrRange(null, CefrLevel.C2)).isTrue();
        assertThat(service.matchesCefrRange(CefrLevel.B1, null)).isTrue();
    }

    @Test
    void resolveStudentCefrPrefersLearnerProfileAndFallsBackToOnboarding() {
        when(learnerProfileRepository.findById(10L))
                .thenReturn(Optional.of(LearnerProfile.builder().studentId(10L).cefrLevel(CefrLevel.B2).build()));
        assertThat(service.resolveStudentCefr(10L)).isEqualTo(CefrLevel.B2);

        when(learnerProfileRepository.findById(11L)).thenReturn(Optional.empty());
        when(onboardingRepository.findByStudentId(11L))
                .thenReturn(Optional.of(StudentOnboarding.builder().placementCefrLevel(CefrLevel.A2).build()));
        assertThat(service.resolveStudentCefr(11L)).isEqualTo(CefrLevel.A2);
    }
}

