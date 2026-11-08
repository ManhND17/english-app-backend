package com.example.english_app.service.classroom;

import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.dto.request.classroom.RejectAssignmentExtensionRequest;
import com.example.english_app.dto.request.classroom.RequestAssignmentExtensionRequest;
import com.example.english_app.dto.request.classroom.TeacherGrantExtensionRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AssignmentExtensionResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.AssignmentExtensionRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentExtensionService {

    private final AssignmentExtensionRepository extensionRepository;
    private final AssignmentRepository assignmentRepository;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final CourseAccessService courseAccessService;
    private final NotificationOutboxService notificationOutboxService;
    private final ClassroomProperties classroomProperties;
    private final ClassroomMapper classroomMapper;

    @Transactional
    public AssignmentExtensionResponse requestExtension(Long studentId, Long courseId, Long assignmentId,
                                                         RequestAssignmentExtensionRequest request) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(ErrorCode.COURSE_NOT_FOUND::toException);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        courseAccessService.requireActiveStudent(studentId, course);

        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(ErrorCode.ASSIGNMENT_NOT_FOUND::toException);
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime originalDeadline = assignment.getDeadlineAt();
        LocalDateTime requested = request.getRequestedDeadline();

        if (originalDeadline == null || requested == null) {
            throw ErrorCode.EXTENSION_INVALID.toException();
        }
        // Student must ask before current deadline expires
        if (now.isAfter(originalDeadline)) {
            throw ErrorCode.EXTENSION_INVALID.toException();
        }
        // Requested deadline must be strictly after original deadline
        if (!requested.isAfter(originalDeadline)) {
            throw ErrorCode.EXTENSION_INVALID.toException();
        }
        // Cannot exceed max days after original deadline
        int maxDays = classroomProperties.getExtension().getMaxDays();
        if (requested.isAfter(originalDeadline.plusDays(maxDays))) {
            throw ErrorCode.EXTENSION_INVALID.toException();
        }

        Optional<AssignmentExtension> existingOpt = extensionRepository
                .findByAssignmentIdAndStudentId(assignmentId, studentId);
        AssignmentExtension entity;
        if (existingOpt.isPresent()) {
            entity = existingOpt.get();
            if (entity.getStatus() == AssignmentExtensionStatus.APPROVED) {
                throw ErrorCode.INVALID_REQUEST.toException();
            }
            if (entity.getStatus() == AssignmentExtensionStatus.REQUESTED) {
                throw ErrorCode.INVALID_REQUEST.toException();
            }
            // If REJECTED, re-request is allowed with new deadline
            entity.setStatus(AssignmentExtensionStatus.REQUESTED);
            entity.setRequestedDeadline(requested);
            entity.setReason(request.getReason());
            entity.setDecidedBy(null);
            entity.setDecidedAt(null);
        } else {
            entity = AssignmentExtension.builder()
                    .assignment(assignment)
                    .student(student)
                    .requestedDeadline(requested)
                    .reason(request.getReason())
                    .status(AssignmentExtensionStatus.REQUESTED)
                    .build();
        }

        AssignmentExtension saved = extensionRepository.save(entity);

        // Notify teacher of course
        User teacher = course.getTeacher();
        if (teacher != null) {
            notificationOutboxService.enqueue(
                    teacher.getId(),
                    NotificationType.SYSTEM,
                    "Yêu cầu gia hạn bài tập",
                    "Học viên " + student.getFullName() + " xin gia hạn bài tập \"" + assignment.getTitle() + "\".",
                    "extension-requested:" + saved.getId() + ":" + now,
                    NotificationOutboxService.target("EXTENSION", "courseId", courseId, "assignmentId", assignmentId, "extensionId", saved.getId()));
        }

        return classroomMapper.toAssignmentExtensionResponse(saved);
    }

    public PageResponse<AssignmentExtensionResponse> listExtensionsForTeacher(
            Long teacherId, Long courseId, Long assignmentId, AssignmentExtensionStatus status, Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(ErrorCode.COURSE_NOT_FOUND::toException);
        courseAccessService.requireCourseTeacher(teacherId, course);

        Page<AssignmentExtension> page = extensionRepository.filterForTeacher(courseId, assignmentId, status, pageable);
        return PageResponse.of(page, page.getContent().stream()
                .map(classroomMapper::toAssignmentExtensionResponse)
                .toList());
    }

    @Transactional
    public AssignmentExtensionResponse approveExtension(Long teacherId, Long courseId, Long extensionId) {
        AssignmentExtension ext = extensionRepository.findByIdForUpdate(extensionId)
                .orElseThrow(ErrorCode.INVALID_REQUEST::toException);
        Assignment assignment = ext.getAssignment();
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());

        if (ext.getStatus() != AssignmentExtensionStatus.REQUESTED) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }

        User teacher = userRepository.findById(teacherId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        LocalDateTime now = LocalDateTime.now();

        ext.setStatus(AssignmentExtensionStatus.APPROVED);
        ext.setDecidedBy(teacher);
        ext.setDecidedAt(now);
        AssignmentExtension saved = extensionRepository.save(ext);

        notificationOutboxService.enqueue(
                ext.getStudent().getId(),
                NotificationType.SYSTEM,
                "Yêu cầu gia hạn được duyệt",
                "Yêu cầu gia hạn bài tập \"" + assignment.getTitle() + "\" đã được giáo viên phê duyệt.",
                "extension-approved:" + saved.getId(),
                NotificationOutboxService.target("ASSIGNMENT", "courseId", courseId, "assignmentId", assignment.getId()));

        return classroomMapper.toAssignmentExtensionResponse(saved);
    }

    @Transactional
    public AssignmentExtensionResponse rejectExtension(Long teacherId, Long courseId, Long extensionId,
                                                        RejectAssignmentExtensionRequest body) {
        AssignmentExtension ext = extensionRepository.findByIdForUpdate(extensionId)
                .orElseThrow(ErrorCode.INVALID_REQUEST::toException);
        Assignment assignment = ext.getAssignment();
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());

        if (ext.getStatus() != AssignmentExtensionStatus.REQUESTED) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }

        User teacher = userRepository.findById(teacherId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        LocalDateTime now = LocalDateTime.now();

        ext.setStatus(AssignmentExtensionStatus.REJECTED);
        ext.setDecidedBy(teacher);
        ext.setDecidedAt(now);
        AssignmentExtension saved = extensionRepository.save(ext);

        String noteText = (body != null && body.getNote() != null && !body.getNote().isBlank())
                ? " Lý do: " + body.getNote().trim() + "."
                : "";

        notificationOutboxService.enqueue(
                ext.getStudent().getId(),
                NotificationType.SYSTEM,
                "Yêu cầu gia hạn không được duyệt",
                "Yêu cầu gia hạn bài tập \"" + assignment.getTitle() + "\" đã bị từ chối." + noteText,
                "extension-rejected:" + saved.getId(),
                NotificationOutboxService.target("ASSIGNMENT", "courseId", courseId, "assignmentId", assignment.getId()));

        return classroomMapper.toAssignmentExtensionResponse(saved);
    }

    @Transactional
    public AssignmentExtensionResponse grantExtensionByTeacher(
            Long teacherId, Long courseId, Long assignmentId, Long studentId, TeacherGrantExtensionRequest request) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(ErrorCode.COURSE_NOT_FOUND::toException);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, course);

        courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .filter(cs -> cs.getStatus() == ClassStudentStatus.ACTIVE)
                .orElseThrow(ErrorCode.STUDENT_NOT_IN_COURSE::toException);

        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(ErrorCode.ASSIGNMENT_NOT_FOUND::toException);
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        User teacher = userRepository.findById(teacherId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        LocalDateTime requested = request.getRequestedDeadline();
        LocalDateTime originalDeadline = assignment.getDeadlineAt();
        if (originalDeadline != null) {
            if (!requested.isAfter(originalDeadline)) {
                throw ErrorCode.EXTENSION_INVALID.toException();
            }
            int maxDays = classroomProperties.getExtension().getMaxDays();
            if (requested.isAfter(originalDeadline.plusDays(maxDays))) {
                throw ErrorCode.EXTENSION_INVALID.toException();
            }
        }

        LocalDateTime now = LocalDateTime.now();
        AssignmentExtension ext = extensionRepository.findByAssignmentIdAndStudentId(assignmentId, studentId)
                .orElseGet(() -> AssignmentExtension.builder()
                        .assignment(assignment)
                        .student(student)
                        .build());
        ext.setRequestedDeadline(requested);
        ext.setReason(request.getReason());
        ext.setStatus(AssignmentExtensionStatus.APPROVED);
        ext.setDecidedBy(teacher);
        ext.setDecidedAt(now);

        AssignmentExtension saved = extensionRepository.save(ext);

        notificationOutboxService.enqueue(
                studentId,
                NotificationType.SYSTEM,
                "Bạn được gia hạn nộp bài",
                "Giáo viên đã gia hạn nộp bài tập \"" + assignment.getTitle() + "\" cho bạn.",
                "extension-granted:" + saved.getId() + ":" + now,
                NotificationOutboxService.target("ASSIGNMENT", "courseId", courseId, "assignmentId", assignmentId));

        return classroomMapper.toAssignmentExtensionResponse(saved);
    }

    public LocalDateTime resolveEffectiveDeadline(Long assignmentId, Long studentId, LocalDateTime defaultDeadline) {
        if (studentId == null || assignmentId == null) {
            return defaultDeadline;
        }
        return extensionRepository.findByAssignmentIdAndStudentIdAndStatus(
                        assignmentId, studentId, AssignmentExtensionStatus.APPROVED)
                .map(AssignmentExtension::getRequestedDeadline)
                .orElse(defaultDeadline);
    }
}
