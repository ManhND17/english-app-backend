package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AdminCourseSuggestionsResponse;
import com.example.english_app.dto.response.classroom.AvailableCourseResponse;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentQueryServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private EnrollmentRequestRepository enrollmentRequestRepository;
    @Mock private UserRepository userRepository;
    @Mock private PlanAccessService planAccessService;
    @Mock private LearnerProfileRepository learnerProfileRepository;
    @Mock private OnboardingRepository onboardingRepository;

    private EnrollmentEligibilityService eligibilityService;
    private EnrollmentQueryService queryService;
    private LocalDate today;
    private User teacher;
    private User student;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(AppTimeZone.ZONE);
        ClassroomProperties properties = new ClassroomProperties();
        eligibilityService = new EnrollmentEligibilityService(
                courseStudentRepository,
                enrollmentRequestRepository,
                planAccessService,
                learnerProfileRepository,
                onboardingRepository,
                properties);
        queryService = new EnrollmentQueryService(
                courseRepository,
                courseStudentRepository,
                enrollmentRequestRepository,
                userRepository,
                planAccessService,
                eligibilityService);

        teacher = User.builder().id(2L).fullName("John Smith").email("john@example.com").role(Role.TEACHER).build();
        student = User.builder().id(10L).fullName("Tran Thi B").email("b@example.com").role(Role.STUDENT).isActive(true).build();
    }

    @Test
    void studentSeesMatchingCoursesWithSeatsAndRequestStateAndExcludesIneligibleOnes() {
        Course exactMatch = course(1L, "IELTS B1", CefrLevel.B1, PlanName.PREMIUM, CourseStatus.ENROLLING, 30, today.plusDays(5));
        Course plusOneFull = course(2L, "Speaking B2 Full", CefrLevel.B2, PlanName.PREMIUM, CourseStatus.ENROLLING, 10, today.plusDays(5));
        Course minusOneRunning = course(3L, "A2 Review", CefrLevel.A2, PlanName.PREMIUM, CourseStatus.IN_PROGRESS, 20, today.minusDays(3));
        Course tooHighCefr = course(4L, "C1 Mastery", CefrLevel.C1, PlanName.PREMIUM, CourseStatus.ENROLLING, 20, today.plusDays(5));
        Course proMaxOnly = course(5L, "Pro Max 1-1", CefrLevel.B1, PlanName.PRO_MAX, CourseStatus.ENROLLING, 10, today.plusDays(5));
        Course alreadyEnrolled = course(6L, "Already In", CefrLevel.B1, PlanName.PREMIUM, CourseStatus.ENROLLING, 20, today.plusDays(5));
        Course pastLateWindow = course(7L, "Started Week 4", CefrLevel.B1, PlanName.PREMIUM, CourseStatus.IN_PROGRESS, 20, today.minusDays(25));

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        when(learnerProfileRepository.findById(10L))
                .thenReturn(Optional.of(LearnerProfile.builder().studentId(10L).cefrLevel(CefrLevel.B1).build()));
        when(courseStudentRepository.findActiveCourseIdsByStudentId(10L)).thenReturn(List.of(6L));
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(
                plusOneFull, exactMatch, minusOneRunning, tooHighCefr, proMaxOnly, alreadyEnrolled, pastLateWindow));

        when(courseStudentRepository.countActiveByCourseIds(anyCollection())).thenReturn(List.of(
                count(1L, 5L),
                count(2L, 10L),
                count(3L, 2L)));

        EnrollmentRequest rejected = EnrollmentRequest.builder()
                .id(99L)
                .course(minusOneRunning)
                .student(student)
                .status(EnrollmentRequestStatus.REJECTED)
                .decisionNote("Chưa phù hợp")
                .createdAt(LocalDateTime.now().minusDays(1))
                .build();
        EnrollmentRequest pending = EnrollmentRequest.builder()
                .id(100L)
                .course(exactMatch)
                .student(student)
                .status(EnrollmentRequestStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        when(enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(any(), anyCollection()))
                .thenReturn(List.of(pending, rejected));

        List<AvailableCourseResponse> available = queryService.getAvailableCoursesForStudent(10L);

        // Full course sorted to end; exactMatch (dist 0) comes before minusOneRunning (dist 1)
        assertThat(available).extracting(AvailableCourseResponse::getId).containsExactly(1L, 3L, 2L);

        AvailableCourseResponse first = available.get(0);
        assertThat(first.isFull()).isFalse();
        assertThat(first.getSeatsLeft()).isEqualTo(25L);
        assertThat(first.getRequestStatus()).isEqualTo("PENDING");
        assertThat(first.isCanRequest()).isFalse();

        AvailableCourseResponse second = available.get(1);
        assertThat(second.getRequestStatus()).isEqualTo("REJECTED");
        assertThat(second.getDecisionNote()).isEqualTo("Chưa phù hợp");
        assertThat(second.isCanRequest()).isTrue();

        AvailableCourseResponse third = available.get(2);
        assertThat(third.isFull()).isTrue();
        assertThat(third.getSeatsLeft()).isEqualTo(0L);
        assertThat(third.getBadgeLabel()).isEqualTo("Hết chỗ");
        assertThat(third.isCanRequest()).isFalse();
    }

    @Test
    void basicStudentGetsEmptyAvailableCourseList() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.BASIC);

        assertThat(queryService.getAvailableCoursesForStudent(10L)).isEmpty();
    }

    @Test
    void adminSuggestionsReturnStudentSummaryAndRejectNonStudent() {
        Course match = course(1L, "Pro Max B1", CefrLevel.B1, PlanName.PRO_MAX, CourseStatus.ENROLLING, 15, today.plusDays(4));
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PRO_MAX);
        when(learnerProfileRepository.findById(10L))
                .thenReturn(Optional.of(LearnerProfile.builder().studentId(10L).cefrLevel(CefrLevel.B1).build()));
        when(courseStudentRepository.findActiveCourseIdsByStudentId(10L)).thenReturn(List.of());
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(match));
        when(courseStudentRepository.countActiveByCourseIds(anyCollection())).thenReturn(List.of());
        when(enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(any(), anyCollection()))
                .thenReturn(List.of());

        AdminCourseSuggestionsResponse response = queryService.getCourseSuggestionsForAdmin(10L);
        assertThat(response.getStudent().getCurrentPlan()).isEqualTo(PlanName.PRO_MAX);
        assertThat(response.getStudent().getCefrLevel()).isEqualTo(CefrLevel.B1);
        assertThat(response.getCourses()).hasSize(1);

        User teacherUser = User.builder().id(2L).role(Role.TEACHER).isActive(true).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(teacherUser));
        assertThatThrownBy(() -> queryService.getCourseSuggestionsForAdmin(2L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
    }

    @Test
    void listRequestsForAdminEnrichesPlanCefrAndSeats() {
        Course c = course(1L, "IELTS B1", CefrLevel.B1, PlanName.PREMIUM, CourseStatus.ENROLLING, 20, today.plusDays(3));
        EnrollmentRequest req = EnrollmentRequest.builder()
                .id(55L)
                .course(c)
                .student(student)
                .status(EnrollmentRequestStatus.PENDING)
                .message("Em muốn học khóa học này")
                .createdAt(LocalDateTime.now())
                .build();
        when(enrollmentRequestRepository.filterForAdmin(EnrollmentRequestStatus.PENDING, 1L, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(req), PageRequest.of(0, 10), 1));
        when(planAccessService.currentPlans(anyCollection())).thenReturn(Map.of(10L, PlanName.PREMIUM));
        when(learnerProfileRepository.findAllById(anyCollection()))
                .thenReturn(List.of(LearnerProfile.builder().studentId(10L).cefrLevel(CefrLevel.B1).build()));
        when(courseStudentRepository.countActiveByCourseIds(anyCollection())).thenReturn(List.of(count(1L, 12L)));

        PageResponse<EnrollmentRequestResponse> page =
                queryService.listRequestsForAdmin(EnrollmentRequestStatus.PENDING, 1L, PageRequest.of(0, 10));

        assertThat(page.getContent()).hasSize(1);
        EnrollmentRequestResponse item = page.getContent().getFirst();
        assertThat(item.getStudentCurrentPlan()).isEqualTo(PlanName.PREMIUM);
        assertThat(item.getStudentCefrLevel()).isEqualTo(CefrLevel.B1);
        assertThat(item.getCourseActiveStudents()).isEqualTo(12L);
        assertThat(item.getCourseSeatsLeft()).isEqualTo(8L);
    }

    @Test
    void waitlistedRequestAndPendingLimitMakeCanRequestFalse() {
        // Regression: WAITLISTED used to leave canRequest=true, so the button led to a 9411 error.
        Course waitlisted = course(1L, "Has waitlist", CefrLevel.B1, PlanName.PREMIUM, CourseStatus.ENROLLING, 30, today.plusDays(5));
        Course free = course(2L, "Free", CefrLevel.B1, PlanName.PREMIUM, CourseStatus.ENROLLING, 30, today.plusDays(5));
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        when(learnerProfileRepository.findById(10L))
                .thenReturn(Optional.of(LearnerProfile.builder().studentId(10L).cefrLevel(CefrLevel.B1).build()));
        when(courseStudentRepository.findActiveCourseIdsByStudentId(10L)).thenReturn(List.of());
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(waitlisted, free));
        when(courseStudentRepository.countActiveByCourseIds(anyCollection())).thenReturn(List.of());
        when(enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(any(), anyCollection()))
                .thenReturn(List.of(EnrollmentRequest.builder().id(9L).course(waitlisted).student(student)
                        .status(EnrollmentRequestStatus.WAITLISTED).build()));
        when(enrollmentRequestRepository.countByStudentIdAndStatusIn(any(), anyCollection())).thenReturn(1L);

        List<AvailableCourseResponse> available = queryService.getAvailableCoursesForStudent(10L);

        assertThat(available).filteredOn(c -> c.getId().equals(1L)).singleElement().satisfies(c -> {
            assertThat(c.getRequestStatus()).isEqualTo("WAITLISTED");
            assertThat(c.isCanRequest()).isFalse();
        });
        assertThat(available).filteredOn(c -> c.getId().equals(2L)).singleElement()
                .satisfies(c -> assertThat(c.isCanRequest()).isTrue());

        // Student at the pending limit: nothing can be requested, matching the 9413 the POST would raise.
        when(enrollmentRequestRepository.countByStudentIdAndStatusIn(any(), anyCollection()))
                .thenReturn((long) new ClassroomProperties().getEnrollment().getMaxPending());
        assertThat(queryService.getAvailableCoursesForStudent(10L)).allSatisfy(c -> assertThat(c.isCanRequest()).isFalse());
    }

    private Course course(Long id, String name, CefrLevel cefr, PlanName plan, CourseStatus status, int max, LocalDate startDate) {
        return Course.builder()
                .id(id)
                .name(name)
                .teacher(teacher)
                .cefrTarget(cefr)
                .requiredPlan(plan)
                .status(status)
                .maxStudents((short) max)
                .isActive(true)
                .startDate(startDate)
                .endDate(startDate.plusDays(60))
                .build();
    }

    private static CourseStudentRepository.CourseCount count(Long courseId, Long total) {
        return new CourseStudentRepository.CourseCount(courseId, total);
    }
}
