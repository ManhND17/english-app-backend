package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.classroom.CreateEnrollmentRequest;
import com.example.english_app.dto.request.classroom.RejectEnrollmentRequest;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.admin.AdminAuditService;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class EnrollmentCommandService {

    private final EnrollmentRequestRepository enrollmentRequestRepository;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final EnrollmentEligibilityService eligibilityService;
    private final EnrollmentLifecycleService lifecycleService;
    private final NotificationOutboxService notificationOutboxService;
    private final PlanAccessService planAccessService;
    private final AdminAuditService adminAuditService;

    @Transactional
    public EnrollmentRequestResponse createRequest(Long studentId, Long courseId, CreateEnrollmentRequest body) {
        // Lock student row so max-pending & duplicate-pending checks serialize cleanly without deadlocking approve().
        User student = userRepository.findByIdForUpdate(studentId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(ErrorCode.COURSE_NOT_FOUND::toException);
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        eligibilityService.requireEligibleForRequest(student, course, today);

        String normalizedMessage = body != null && body.getMessage() != null && !body.getMessage().isBlank()
                ? body.getMessage().trim()
                : null;
        EnrollmentRequest saved = enrollmentRequestRepository.saveAndFlush(EnrollmentRequest.builder()
                .course(course)
                .student(student)
                .status(EnrollmentRequestStatus.PENDING)
                .message(normalizedMessage)
                .build());

        lifecycleService.notifyNewPendingRequestToAdmins(course, saved);
        return toResponse(saved, course, student);
    }

    @Transactional
    public EnrollmentRequestResponse cancelRequest(Long studentId, Long requestId) {
        EnrollmentRequest request = enrollmentRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(ErrorCode.ENROLLMENT_REQUEST_NOT_FOUND::toException);
        if (!request.getStudent().getId().equals(studentId)) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
        if (request.getStatus() != EnrollmentRequestStatus.PENDING && request.getStatus() != EnrollmentRequestStatus.WAITLISTED) {
            throw ErrorCode.ENROLLMENT_REQUEST_NOT_PENDING.toException();
        }

        String reason = "Học viên tự hủy yêu cầu";
        request.setStatus(EnrollmentRequestStatus.CANCELLED);
        request.setDecisionNote(reason);
        request.setDecidedAt(LocalDateTime.now(AppTimeZone.ZONE));
        EnrollmentRequest saved = enrollmentRequestRepository.save(request);

        Course course = request.getCourse();
        notificationOutboxService.enqueue(
                studentId,
                NotificationType.SYSTEM,
                "Đã hủy yêu cầu vào khóa học " + course.getName(),
                "Bạn đã hủy yêu cầu tham gia khóa học " + course.getName() + ". Lý do: " + reason + ".",
                "enrollment-self-cancelled:" + saved.getId(),
                NotificationOutboxService.target("AVAILABLE_COURSES", "courseId", course.getId()));
        return toResponse(saved, course, request.getStudent());
    }

    @Transactional
    public EnrollmentRequestResponse approveRequest(Long requestId, Long adminId) {
        // Lock classes row FIRST via scalar lookup, then enrollment_requests row, to avoid deadlocks under concurrency.
        Long courseId = enrollmentRequestRepository.findCourseIdById(requestId)
                .orElseThrow(ErrorCode.ENROLLMENT_REQUEST_NOT_FOUND::toException);
        Course course = courseRepository.findByIdForUpdate(courseId)
                .orElseThrow(ErrorCode.COURSE_NOT_FOUND::toException);
        EnrollmentRequest request = enrollmentRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(ErrorCode.ENROLLMENT_REQUEST_NOT_FOUND::toException);

        if (request.getStatus() == EnrollmentRequestStatus.CANCELLED
                && EnrollmentLifecycleService.REASON_COURSE_FULL.equals(request.getDecisionNote())) {
            throw ErrorCode.COURSE_FULL.toException();
        }
        if (request.getStatus() != EnrollmentRequestStatus.PENDING && request.getStatus() != EnrollmentRequestStatus.WAITLISTED) {
            throw ErrorCode.ENROLLMENT_REQUEST_NOT_PENDING.toException();
        }

        User admin = userRepository.findById(adminId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        User student = request.getStudent();
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        eligibilityService.requireEligibleForApproval(student, course, today);

        CourseStudent enrollment = courseStudentRepository.findByCourseIdAndStudentId(courseId, student.getId())
                .orElseGet(() -> CourseStudent.builder()
                        .course(course)
                        .student(student)
                        .build());
        enrollment.setStatus(ClassStudentStatus.ACTIVE);
        enrollment.setJoinedAt(now);
        courseStudentRepository.saveAndFlush(enrollment);

        request.setStatus(EnrollmentRequestStatus.APPROVED);
        request.setDecidedBy(admin);
        request.setDecidedAt(now);
        EnrollmentRequest saved = enrollmentRequestRepository.save(request);

        notificationOutboxService.enqueue(
                student.getId(),
                NotificationType.SYSTEM,
                "Yêu cầu vào khóa học đã được duyệt",
                "Bạn đã được duyệt tham gia khóa học " + course.getName() + ". Vào khóa học để bắt đầu học ngay.",
                "enrollment-approved:" + saved.getId(),
                NotificationOutboxService.target("COURSE", "courseId", courseId));
        lifecycleService.notifyTeacherStudentJoined(course, student, "req:" + saved.getId());

        long activeAfter = courseStudentRepository.countByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE);
        if (activeAfter >= eligibilityService.effectiveMaxStudents(course)) {
            lifecycleService.waitlistPendingForCourse(course, adminId, EnrollmentLifecycleService.REASON_COURSE_FULL);
        }
        adminAuditService.record(AdminAuditAction.ENROLLMENT_APPROVED, saved.getId(), course.getName(),
                "Học viên #" + student.getId());
        return toResponse(saved, course, student);
    }

    @Transactional
    public EnrollmentRequestResponse rejectRequest(Long requestId, Long adminId, RejectEnrollmentRequest body) {
        EnrollmentRequest request = enrollmentRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(ErrorCode.ENROLLMENT_REQUEST_NOT_FOUND::toException);
        if (request.getStatus() != EnrollmentRequestStatus.PENDING && request.getStatus() != EnrollmentRequestStatus.WAITLISTED) {
            throw ErrorCode.ENROLLMENT_REQUEST_NOT_PENDING.toException();
        }
        User admin = userRepository.findById(adminId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        String note = body.getNote().trim();
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);

        request.setStatus(EnrollmentRequestStatus.REJECTED);
        request.setDecisionNote(note);
        request.setDecidedBy(admin);
        request.setDecidedAt(now);
        EnrollmentRequest saved = enrollmentRequestRepository.save(request);

        Course course = request.getCourse();
        notificationOutboxService.enqueue(
                request.getStudent().getId(),
                NotificationType.SYSTEM,
                "Yêu cầu vào khóa học chưa được duyệt",
                "Yêu cầu tham gia khóa học " + course.getName() + " đã bị từ chối. Lý do: " + note + ".",
                "enrollment-rejected:" + saved.getId(),
                NotificationOutboxService.target("AVAILABLE_COURSES", "courseId", course.getId()));
        adminAuditService.record(AdminAuditAction.ENROLLMENT_REJECTED, saved.getId(), course.getName(),
                "Học viên #" + request.getStudent().getId() + " · Lý do: " + note);
        return toResponse(saved, course, request.getStudent());
    }

    private EnrollmentRequestResponse toResponse(EnrollmentRequest req, Course course, User student) {
        int maxStudents = eligibilityService.effectiveMaxStudents(course);
        long activeStudents = courseStudentRepository.countByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE);
        long seatsLeft = Math.max(0L, maxStudents - activeStudents);
        return EnrollmentRequestResponse.builder()
                .id(req.getId())
                .courseId(course.getId())
                .courseName(course.getName())
                .courseRequiredPlan(eligibilityService.normalizeRequiredPlan(course.getRequiredPlan()))
                .courseCefrTarget(course.getCefrTarget())
                .courseStatus(course.getStatus())
                .courseMaxStudents(maxStudents)
                .courseActiveStudents(activeStudents)
                .courseSeatsLeft(seatsLeft)
                .teacherName(course.getTeacher() != null ? course.getTeacher().getFullName() : null)
                .studentId(student.getId())
                .studentName(student.getFullName())
                .studentEmail(student.getEmail())
                .studentAvatarUrl(student.getAvatarUrl())
                .studentCurrentPlan(planAccessService.currentPlan(student.getId()))
                .studentCefrLevel(eligibilityService.resolveStudentCefr(student.getId()))
                .status(req.getStatus())
                .message(req.getMessage())
                .decisionNote(req.getDecisionNote())
                .decidedById(req.getDecidedBy() != null ? req.getDecidedBy().getId() : null)
                .decidedByName(req.getDecidedBy() != null ? req.getDecidedBy().getFullName() : null)
                .createdAt(req.getCreatedAt())
                .decidedAt(req.getDecidedAt())
                .build();
    }
}

