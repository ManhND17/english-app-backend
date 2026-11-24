package com.example.english_app.service.classroom;

import com.example.english_app.service.admin.AdminAuditService;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.dto.request.classroom.CreateEnrollmentRequest;
import com.example.english_app.dto.request.classroom.RejectEnrollmentRequest;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.NotificationType;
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
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrollmentCommandServiceTest {

    @Mock private EnrollmentRequestRepository enrollmentRequestRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private UserRepository userRepository;
    @Mock private EnrollmentLifecycleService lifecycleService;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private PlanAccessService planAccessService;
    @Mock private AdminAuditService adminAuditService;
    @Mock private LearnerProfileRepository learnerProfileRepository;
    @Mock private OnboardingRepository onboardingRepository;

    private EnrollmentEligibilityService eligibilityService;
    private EnrollmentCommandService service;

    private User admin;
    private User teacher;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        eligibilityService = new EnrollmentEligibilityService(
                courseStudentRepository,
                enrollmentRequestRepository,
                planAccessService,
                learnerProfileRepository,
                onboardingRepository,
                new ClassroomProperties());
        service = new EnrollmentCommandService(
                enrollmentRequestRepository,
                courseRepository,
                courseStudentRepository,
                userRepository,
                eligibilityService,
                lifecycleService,
                notificationOutboxService,
                planAccessService,
                adminAuditService);

        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        admin = User.builder().id(1L).fullName("Admin").email("admin@example.com").role(Role.ADMIN).isActive(true).build();
        teacher = User.builder().id(2L).fullName("Teacher").email("teacher@example.com").role(Role.TEACHER).isActive(true).build();
        student = User.builder().id(10L).fullName("Student A").email("student@example.com").role(Role.STUDENT).isActive(true).build();
        course = Course.builder()
                .id(20L)
                .name("IELTS B1")
                .teacher(teacher)
                .cefrTarget(CefrLevel.B1)
                .requiredPlan(PlanName.PREMIUM)
                .status(CourseStatus.ENROLLING)
                .maxStudents((short) 2)
                .isActive(true)
                .startDate(today.plusDays(5))
                .endDate(today.plusDays(60))
                .build();
    }

    @Test
    void createRequestLocksStudentNormalizesBlankMessageAndNotifiesAdmins() {
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(student));
        when(courseRepository.findById(20L)).thenReturn(Optional.of(course));
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(0L);
        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L)).thenReturn(Optional.empty());
        when(enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(eq(20L), eq(10L), anyCollection()))
                .thenReturn(false);
        when(enrollmentRequestRepository.countByStudentIdAndStatusIn(eq(10L), anyCollection())).thenReturn(0L);
        when(enrollmentRequestRepository.saveAndFlush(any(EnrollmentRequest.class))).thenAnswer(inv -> {
            EnrollmentRequest r = inv.getArgument(0);
            r.setId(500L);
            return r;
        });
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);

        EnrollmentRequestResponse response = service.createRequest(10L, 20L, new CreateEnrollmentRequest("   "));

        assertThat(response.getId()).isEqualTo(500L);
        assertThat(response.getStatus()).isEqualTo(EnrollmentRequestStatus.PENDING);
        assertThat(response.getMessage()).isNull();
        verify(userRepository).findByIdForUpdate(10L);
        verify(lifecycleService).notifyNewPendingRequestToAdmins(eq(course), any(EnrollmentRequest.class));
    }

    @Test
    void createRequestRejectsDuplicatePendingOrExceedingMaxPending() {
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(student));
        when(courseRepository.findById(20L)).thenReturn(Optional.of(course));
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(0L);
        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L)).thenReturn(Optional.empty());
        when(enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(eq(20L), eq(10L), anyCollection()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createRequest(10L, 20L, null))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ENROLLMENT_REQUEST_EXISTS));

        when(enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(eq(20L), eq(10L), anyCollection()))
                .thenReturn(false);
        when(enrollmentRequestRepository.countByStudentIdAndStatusIn(eq(10L), anyCollection())).thenReturn(3L);

        assertThatThrownBy(() -> service.createRequest(10L, 20L, null))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_ENROLLMENT_REQUESTS));
    }

    @Test
    void cancelRequestValidatesOwnershipAndPendingStatus() {
        EnrollmentRequest req = pendingRequest(500L);
        when(enrollmentRequestRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(req));

        assertThatThrownBy(() -> service.cancelRequest(99L, 500L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        req.setStatus(EnrollmentRequestStatus.APPROVED);
        assertThatThrownBy(() -> service.cancelRequest(10L, 500L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ENROLLMENT_REQUEST_NOT_PENDING));

        req.setStatus(EnrollmentRequestStatus.PENDING);
        when(enrollmentRequestRepository.save(req)).thenReturn(req);
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);

        EnrollmentRequestResponse cancelled = service.cancelRequest(10L, 500L);
        assertThat(cancelled.getStatus()).isEqualTo(EnrollmentRequestStatus.CANCELLED);
        assertThat(cancelled.getDecisionNote()).isEqualTo("Học viên tự hủy yêu cầu");
        verify(notificationOutboxService).enqueue(eq(10L), eq(NotificationType.SYSTEM), anyString(), anyString(),
                eq("enrollment-self-cancelled:500"), any());
    }

    @Test
    void ownerCancelsAWaitlistedRequestAndAnUnknownIdIsNotFound() {
        EnrollmentRequest req = pendingRequest(502L);
        req.setStatus(EnrollmentRequestStatus.WAITLISTED);
        when(enrollmentRequestRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(req));
        when(enrollmentRequestRepository.save(req)).thenReturn(req);
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);

        assertThat(service.cancelRequest(10L, 502L).getStatus()).isEqualTo(EnrollmentRequestStatus.CANCELLED);

        assertThatThrownBy(() -> service.cancelRequest(10L, 404L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ENROLLMENT_REQUEST_NOT_FOUND));
    }

    @Test
    void approveRequestAcquiresCourseLockBeforeRequestLockAndEnrollsStudent() {
        EnrollmentRequest req = pendingRequest(501L);
        when(enrollmentRequestRepository.findCourseIdById(501L)).thenReturn(Optional.of(20L));
        when(courseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(course));
        when(enrollmentRequestRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(req));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        // Before approval: 0/2 seats; after approval: 1/2 seats -> does NOT auto-cancel others yet
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(0L, 1L, 1L);
        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L)).thenReturn(Optional.empty());
        when(courseStudentRepository.saveAndFlush(any(CourseStudent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(enrollmentRequestRepository.save(req)).thenReturn(req);
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);

        EnrollmentRequestResponse response = service.approveRequest(501L, 1L);

        InOrder order = inOrder(enrollmentRequestRepository, courseRepository);
        order.verify(enrollmentRequestRepository).findCourseIdById(501L);
        order.verify(courseRepository).findByIdForUpdate(20L);
        order.verify(enrollmentRequestRepository).findByIdForUpdate(501L);

        assertThat(response.getStatus()).isEqualTo(EnrollmentRequestStatus.APPROVED);
        verify(notificationOutboxService).enqueue(eq(10L), eq(NotificationType.SYSTEM),
                eq("Yêu cầu vào khóa học đã được duyệt"), anyString(), eq("enrollment-approved:501"), any());
        verify(lifecycleService).notifyTeacherStudentJoined(course, student, "req:501");
        verify(lifecycleService, never()).cancelPendingForCourse(any(), any(), anyString());
    }

    @Test
    void approveLastSeatAutoCancelsRemainingPendingAndConcurrentLoserGetsCourseFull() {
        EnrollmentRequest req = pendingRequest(502L);
        when(enrollmentRequestRepository.findCourseIdById(502L)).thenReturn(Optional.of(20L));
        when(courseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(course));
        when(enrollmentRequestRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(req));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        // 1/2 seats before, 2/2 seats after -> triggers auto-cancel
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(1L, 2L, 2L);
        CourseStudent formerInactive = CourseStudent.builder()
                .id(88L).course(course).student(student).status(ClassStudentStatus.INACTIVE).build();
        when(courseStudentRepository.findByCourseIdAndStudentId(20L, 10L)).thenReturn(Optional.of(formerInactive));
        when(courseStudentRepository.saveAndFlush(formerInactive)).thenReturn(formerInactive);
        when(enrollmentRequestRepository.save(req)).thenReturn(req);

        service.approveRequest(502L, 1L);

        assertThat(formerInactive.getStatus()).isEqualTo(ClassStudentStatus.ACTIVE);
        assertThat(formerInactive.getJoinedAt()).isNotNull();
        verify(lifecycleService).waitlistPendingForCourse(course, 1L, EnrollmentLifecycleService.REASON_COURSE_FULL);

        // Concurrent second admin sees request auto-cancelled with REASON_COURSE_FULL -> returns COURSE_FULL (9409)
        EnrollmentRequest loserReq = pendingRequest(503L);
        loserReq.setStatus(EnrollmentRequestStatus.CANCELLED);
        loserReq.setDecisionNote(EnrollmentLifecycleService.REASON_COURSE_FULL);
        when(enrollmentRequestRepository.findCourseIdById(503L)).thenReturn(Optional.of(20L));
        when(enrollmentRequestRepository.findByIdForUpdate(503L)).thenReturn(Optional.of(loserReq));

        assertThatThrownBy(() -> service.approveRequest(503L, 1L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_FULL));
    }

    @Test
    void approveRejectsFullCourseOrLostPlan() {
        EnrollmentRequest req = pendingRequest(504L);
        when(enrollmentRequestRepository.findCourseIdById(504L)).thenReturn(Optional.of(20L));
        when(courseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(course));
        when(enrollmentRequestRepository.findByIdForUpdate(504L)).thenReturn(Optional.of(req));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(false);
        assertThatThrownBy(() -> service.approveRequest(504L, 1L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_PLAN_REQUIRED));

        when(planAccessService.canAttend(10L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.countByCourseIdAndStatus(20L, ClassStudentStatus.ACTIVE)).thenReturn(2L);
        assertThatThrownBy(() -> service.approveRequest(504L, 1L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_FULL));
    }

    @Test
    void rejectRequestStoresTrimmedNoteAndNotifiesStudent() {
        EnrollmentRequest req = pendingRequest(505L);
        when(enrollmentRequestRepository.findByIdForUpdate(505L)).thenReturn(Optional.of(req));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(enrollmentRequestRepository.save(req)).thenReturn(req);
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);

        EnrollmentRequestResponse response =
                service.rejectRequest(505L, 1L, new RejectEnrollmentRequest("  Trình độ chưa đạt  "));

        assertThat(response.getStatus()).isEqualTo(EnrollmentRequestStatus.REJECTED);
        assertThat(response.getDecisionNote()).isEqualTo("Trình độ chưa đạt");
        assertThat(response.getDecidedById()).isEqualTo(1L);
        verify(notificationOutboxService).enqueue(eq(10L), eq(NotificationType.SYSTEM),
                eq("Yêu cầu vào khóa học chưa được duyệt"), anyString(), eq("enrollment-rejected:505"), any());
    }

    private EnrollmentRequest pendingRequest(Long id) {
        return EnrollmentRequest.builder()
                .id(id)
                .course(course)
                .student(student)
                .status(EnrollmentRequestStatus.PENDING)
                .build();
    }
}

