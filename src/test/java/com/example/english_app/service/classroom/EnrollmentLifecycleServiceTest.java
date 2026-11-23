package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentLifecycleServiceTest {

    @Mock private EnrollmentRequestRepository enrollmentRequestRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private UserRepository userRepository;
    @Mock private PlanAccessService planAccessService;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private LearnerProfileRepository learnerProfileRepository;
    @Mock private OnboardingRepository onboardingRepository;

    private ClassroomProperties properties;
    private EnrollmentEligibilityService eligibilityService;
    private EnrollmentLifecycleService service;

    private User student;
    private Course premiumCourse;
    private Course proMaxCourse;

    @BeforeEach
    void setUp() {
        properties = new ClassroomProperties();
        eligibilityService = new EnrollmentEligibilityService(
                courseStudentRepository,
                enrollmentRequestRepository,
                planAccessService,
                learnerProfileRepository,
                onboardingRepository,
                properties);
        service = new EnrollmentLifecycleService(
                enrollmentRequestRepository,
                courseStudentRepository,
                userRepository,
                planAccessService,
                notificationOutboxService,
                properties,
                eligibilityService);

        student = User.builder()
                .id(10L)
                .fullName("Nguyen Thi Hoa")
                .email("hoa@example.com")
                .role(Role.STUDENT)
                .isActive(true)
                .build();
        premiumCourse = Course.builder()
                .id(21L)
                .name("Premium B1")
                .requiredPlan(PlanName.PREMIUM)
                .status(CourseStatus.ENROLLING)
                .maxStudents((short) 30)
                .isActive(true)
                .build();
        proMaxCourse = Course.builder()
                .id(22L)
                .name("Pro Max B2")
                .requiredPlan(PlanName.PRO_MAX)
                .status(CourseStatus.ENROLLING)
                .maxStudents((short) 10)
                .isActive(true)
                .build();
    }

    @Test
    void notifyNewPendingRequestCoalescesPerCourseAndDayWhenMultiplePendingExist() {
        EnrollmentRequest req = EnrollmentRequest.builder().id(101L).course(premiumCourse).student(student).build();
        when(userRepository.findActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(1L));

        when(enrollmentRequestRepository.countByCourseIdAndStatus(21L, EnrollmentRequestStatus.PENDING)).thenReturn(1L);
        service.notifyNewPendingRequestToAdmins(premiumCourse, req);
        verify(notificationOutboxService).enqueue(eq(1L), eq(NotificationType.SYSTEM),
                eq("Có yêu cầu vào khóa học mới"), anyString(), eq("enrollment-new:req:101:admin:1"), any());

        when(enrollmentRequestRepository.countByCourseIdAndStatus(21L, EnrollmentRequestStatus.PENDING)).thenReturn(4L);
        service.notifyNewPendingRequestToAdmins(premiumCourse, req);
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        verify(notificationOutboxService).enqueue(eq(1L), eq(NotificationType.SYSTEM),
                contains("Premium B1"), contains("4 yêu cầu"),
                eq("enrollment-new-batch:21:" + today + ":admin:1"), any());
    }

    @Test
    void notifyAdminsPlanActivatedOnlyFiresForActiveStudentsWithPaidPlan() {
        when(userRepository.findActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(1L, 2L));

        service.notifyAdminsPlanActivated(student, PlanName.PRO_MAX, "admin:77");
        verify(notificationOutboxService).enqueue(eq(1L), eq(NotificationType.SYSTEM),
                contains("Pro Max"), contains("hoa@example.com"),
                eq("plan-activated-admin:admin:77:user:10:admin:1"), any());
        verify(notificationOutboxService).enqueue(eq(2L), eq(NotificationType.SYSTEM),
                contains("Pro Max"), contains("hoa@example.com"),
                eq("plan-activated-admin:admin:77:user:10:admin:2"), any());

        service.notifyAdminsPlanActivated(student, PlanName.BASIC, "basic:1");
        User teacher = User.builder().id(9L).role(Role.TEACHER).isActive(true).build();
        service.notifyAdminsPlanActivated(teacher, PlanName.PREMIUM, "teacher:1");
        User inactive = User.builder().id(12L).role(Role.STUDENT).isActive(false).build();
        service.notifyAdminsPlanActivated(inactive, PlanName.PREMIUM, "inactive:1");
        verify(notificationOutboxService, never()).enqueue(any(), any(), anyString(), anyString(), contains("basic:1"), any());
        verify(notificationOutboxService, never()).enqueue(any(), any(), anyString(), anyString(), contains("teacher:1"), any());
        verify(notificationOutboxService, never()).enqueue(any(), any(), anyString(), anyString(), contains("inactive:1"), any());
    }

    @Test
    void cancelIneligiblePendingPreservesPremiumRequestsOnDowngradeFromProMaxToPremium() {
        EnrollmentRequest premiumReq = EnrollmentRequest.builder()
                .id(301L).course(premiumCourse).student(student).status(EnrollmentRequestStatus.PENDING).build();
        EnrollmentRequest proMaxReq = EnrollmentRequest.builder()
                .id(302L).course(proMaxCourse).student(student).status(EnrollmentRequestStatus.PENDING).build();
        when(enrollmentRequestRepository.findByStudentIdAndStatusIn(10L,
                List.of(EnrollmentRequestStatus.PENDING, EnrollmentRequestStatus.WAITLISTED)))
                .thenReturn(List.of(premiumReq, proMaxReq));
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);

        int cancelled = service.cancelIneligiblePendingForStudent(10L);

        assertThat(cancelled).isEqualTo(1);
        assertThat(premiumReq.getStatus()).isEqualTo(EnrollmentRequestStatus.PENDING);
        assertThat(proMaxReq.getStatus()).isEqualTo(EnrollmentRequestStatus.CANCELLED);
        assertThat(proMaxReq.getDecisionNote()).isEqualTo(EnrollmentLifecycleService.REASON_PLAN_LOST);
        verify(notificationOutboxService).enqueue(eq(10L), eq(NotificationType.SYSTEM), anyString(), anyString(),
                eq("enrollment-cancelled:302"), any());
        verify(notificationOutboxService, never()).enqueue(any(), any(), anyString(), anyString(),
                eq("enrollment-cancelled:301"), any());
    }

    @Test
    void completePendingOnDirectAddMarksPendingAsApproved() {
        EnrollmentRequest req = EnrollmentRequest.builder()
                .id(401L).course(premiumCourse).student(student).status(EnrollmentRequestStatus.PENDING).build();
        User admin = User.builder().id(1L).fullName("Admin").build();
        when(enrollmentRequestRepository.findByCourseIdAndStudentIdAndStatus(21L, 10L, EnrollmentRequestStatus.PENDING))
                .thenReturn(Optional.of(req));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        service.completePendingOnDirectAdd(21L, 10L, 1L);

        assertThat(req.getStatus()).isEqualTo(EnrollmentRequestStatus.APPROVED);
        assertThat(req.getDecidedBy()).isSameAs(admin);
        verify(enrollmentRequestRepository).save(req);
    }

    @Test
    void runDailyCleanupCancelsEndedAndPlanLostWaitlistsFullAndKeepsValidOnes() {
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        Course ended = Course.builder().id(23L).name("Ended").requiredPlan(PlanName.PREMIUM)
                .status(CourseStatus.ENDED).maxStudents((short) 30).isActive(true).build();
        Course full = Course.builder().id(24L).name("Full").requiredPlan(PlanName.PREMIUM)
                .status(CourseStatus.ENROLLING).maxStudents((short) 5).isActive(true)
                .startDate(today.plusDays(2)).endDate(today.plusDays(30)).build();

        EnrollmentRequest endedReq = EnrollmentRequest.builder()
                .id(501L).course(ended).student(student).status(EnrollmentRequestStatus.PENDING).build();
        EnrollmentRequest fullReq = EnrollmentRequest.builder()
                .id(502L).course(full).student(student).status(EnrollmentRequestStatus.PENDING).build();
        EnrollmentRequest lostPlanReq = EnrollmentRequest.builder()
                .id(503L).course(proMaxCourse).student(student).status(EnrollmentRequestStatus.PENDING).build();
        EnrollmentRequest validReq = EnrollmentRequest.builder()
                .id(504L).course(premiumCourse).student(student).status(EnrollmentRequestStatus.PENDING).build();

        when(enrollmentRequestRepository.findAllPendingDetailed())
                .thenReturn(List.of(endedReq, fullReq, lostPlanReq, validReq));
        when(courseStudentRepository.countActiveByCourseIds(anyCollection())).thenReturn(List.of(count(24L, 5L)));
        when(planAccessService.currentPlans(anyCollection())).thenReturn(Map.of(10L, PlanName.PREMIUM));

        int cancelled = service.runDailyCleanup();

        assertThat(cancelled).isEqualTo(3);
        assertThat(endedReq.getStatus()).isEqualTo(EnrollmentRequestStatus.CANCELLED);
        assertThat(endedReq.getDecisionNote()).isEqualTo(EnrollmentLifecycleService.REASON_COURSE_CLOSED);
        assertThat(fullReq.getStatus()).isEqualTo(EnrollmentRequestStatus.WAITLISTED);
        assertThat(fullReq.getDecisionNote()).isEqualTo(EnrollmentLifecycleService.REASON_COURSE_FULL);
        assertThat(lostPlanReq.getStatus()).isEqualTo(EnrollmentRequestStatus.CANCELLED);
        assertThat(lostPlanReq.getDecisionNote()).isEqualTo(EnrollmentLifecycleService.REASON_PLAN_LOST);
        assertThat(validReq.getStatus()).isEqualTo(EnrollmentRequestStatus.PENDING);
    }

    @Test
    void remindStalePendingRequestsBatchesPerCoursePerAdmin() {
        EnrollmentRequest stale1 = EnrollmentRequest.builder()
                .id(601L).course(premiumCourse).student(student)
                .createdAt(LocalDateTime.now().minusDays(3)).build();
        EnrollmentRequest stale2 = EnrollmentRequest.builder()
                .id(602L).course(premiumCourse).student(student)
                .createdAt(LocalDateTime.now().minusDays(4)).build();
        when(enrollmentRequestRepository.findPendingOlderThan(any())).thenReturn(List.of(stale1, stale2));
        when(userRepository.findActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(1L));

        int coursesReminded = service.remindStalePendingRequests();

        assertThat(coursesReminded).isEqualTo(1);
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        verify(notificationOutboxService).enqueue(eq(1L), eq(NotificationType.SYSTEM),
                contains("Premium B1"), contains("2 yêu cầu tham gia chờ duyệt quá 2 ngày"),
                eq("enrollment-remind:21:" + today + ":admin:1"), any());

        when(enrollmentRequestRepository.findPendingOlderThan(any())).thenReturn(List.of());
        assertThat(service.remindStalePendingRequests()).isZero();
        verifyNoInteractions(planAccessService);
    }

    private static CourseStudentRepository.CourseCount count(Long courseId, Long total) {
        return new CourseStudentRepository.CourseCount(courseId, total);
    }
}
