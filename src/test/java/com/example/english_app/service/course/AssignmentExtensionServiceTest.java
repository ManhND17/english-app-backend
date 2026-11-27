package com.example.english_app.service.course;

import com.example.english_app.config.CourseProperties;
import com.example.english_app.dto.request.course.RejectAssignmentExtensionRequest;
import com.example.english_app.dto.request.course.RequestAssignmentExtensionRequest;
import com.example.english_app.dto.request.course.TeacherGrantExtensionRequest;
import com.example.english_app.dto.response.course.AssignmentExtensionResponse;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.AssignmentExtension;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseStudent;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.CourseMapper;
import com.example.english_app.repository.course.AssignmentExtensionRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssignmentExtensionServiceTest {

    @Mock private AssignmentExtensionRepository extensionRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private CourseMapper courseMapper;
    @Mock private CourseProperties courseProperties;

    @InjectMocks private AssignmentExtensionService service;

    private Course course;
    private Assignment assignment;
    private User student;
    private User teacher;
    private CourseProperties.Extension extensionConfig;

    @BeforeEach
    void setUp() {
        course = Course.builder().id(10L).name("English Pro").status(CourseStatus.IN_PROGRESS).build();
        teacher = User.builder().id(2L).fullName("Teacher One").build();
        course.setTeacher(teacher);
        student = User.builder().id(7L).fullName("Student Seven").build();

        assignment = Assignment.builder()
                .id(50L)
                .course(course)
                .title("Homework 1")
                .deadlineAt(LocalDateTime.now().plusDays(2))
                .build();

        extensionConfig = new CourseProperties.Extension();
        extensionConfig.setMaxDays(7);
        lenient().when(courseProperties.getExtension()).thenReturn(extensionConfig);
    }

    @Test
    void studentCanRequestExtensionBeforeDeadlineWithinMaxDays() {
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));
        when(extensionRepository.findByAssignmentIdAndStudentId(50L, 7L)).thenReturn(Optional.empty());
        when(extensionRepository.save(any(AssignmentExtension.class))).thenAnswer(inv -> inv.getArgument(0));
        when(courseMapper.toAssignmentExtensionResponse(any())).thenReturn(
                AssignmentExtensionResponse.builder().id(1L).status(AssignmentExtensionStatus.REQUESTED).build());

        LocalDateTime requested = assignment.getDeadlineAt().plusDays(3);
        RequestAssignmentExtensionRequest req = RequestAssignmentExtensionRequest.builder()
                .requestedDeadline(requested)
                .reason("Need more time to review")
                .build();

        AssignmentExtensionResponse res = service.requestExtension(7L, 10L, 50L, req);

        assertNotNull(res);
        verify(courseAccessService).requireActiveStudent(7L, course);
        verify(notificationOutboxService).enqueue(eq(2L), eq(NotificationType.SYSTEM),
                eq("Yêu cầu gia hạn bài tập"), any(), any(), any());
    }

    @Test
    void studentRequestFailsIfDeadlineAlreadyPassed() {
        assignment.setDeadlineAt(LocalDateTime.now().minusHours(1));
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));

        RequestAssignmentExtensionRequest req = RequestAssignmentExtensionRequest.builder()
                .requestedDeadline(LocalDateTime.now().plusDays(2))
                .build();

        AppException ex = assertThrows(AppException.class, () -> service.requestExtension(7L, 10L, 50L, req));
        assertEquals(ErrorCode.EXTENSION_INVALID, ex.getErrorCode());
    }

    @Test
    void studentRequestFailsIfRequestedExceedsMaxDays() {
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));

        LocalDateTime requested = assignment.getDeadlineAt().plusDays(8);
        RequestAssignmentExtensionRequest req = RequestAssignmentExtensionRequest.builder()
                .requestedDeadline(requested)
                .build();

        AppException ex = assertThrows(AppException.class, () -> service.requestExtension(7L, 10L, 50L, req));
        assertEquals(ErrorCode.EXTENSION_INVALID, ex.getErrorCode());
    }

    @Test
    void studentRequestFailsIfCourseEnded() {
        course.setStatus(CourseStatus.ENDED);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));

        RequestAssignmentExtensionRequest req = RequestAssignmentExtensionRequest.builder()
                .requestedDeadline(LocalDateTime.now().plusDays(1))
                .build();

        AppException ex = assertThrows(AppException.class, () -> service.requestExtension(7L, 10L, 50L, req));
        assertEquals(ErrorCode.COURSE_CLOSED, ex.getErrorCode());
    }

    @Test
    void teacherCanApprovePendingExtension() {
        AssignmentExtension ext = AssignmentExtension.builder()
                .id(100L)
                .assignment(assignment)
                .student(student)
                .requestedDeadline(assignment.getDeadlineAt().plusDays(3))
                .status(AssignmentExtensionStatus.REQUESTED)
                .build();

        when(extensionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(ext));
        when(userRepository.findById(2L)).thenReturn(Optional.of(teacher));
        when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(courseMapper.toAssignmentExtensionResponse(any())).thenReturn(
                AssignmentExtensionResponse.builder().id(100L).status(AssignmentExtensionStatus.APPROVED).build());

        AssignmentExtensionResponse res = service.approveExtension(2L, 10L, 100L);

        assertEquals(AssignmentExtensionStatus.APPROVED, res.getStatus());
        assertEquals(AssignmentExtensionStatus.APPROVED, ext.getStatus());
        assertEquals(teacher, ext.getDecidedBy());
        verify(notificationOutboxService).enqueue(eq(7L), eq(NotificationType.SYSTEM),
                eq("Yêu cầu gia hạn được duyệt"), any(), eq("extension-approved:100"), any());
    }

    @Test
    void teacherCanRejectPendingExtensionWithNote() {
        AssignmentExtension ext = AssignmentExtension.builder()
                .id(100L)
                .assignment(assignment)
                .student(student)
                .requestedDeadline(assignment.getDeadlineAt().plusDays(3))
                .status(AssignmentExtensionStatus.REQUESTED)
                .build();

        when(extensionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(ext));
        when(userRepository.findById(2L)).thenReturn(Optional.of(teacher));
        when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(courseMapper.toAssignmentExtensionResponse(any())).thenReturn(
                AssignmentExtensionResponse.builder().id(100L).status(AssignmentExtensionStatus.REJECTED).build());

        RejectAssignmentExtensionRequest req = RejectAssignmentExtensionRequest.builder()
                .note("Reason is not acceptable")
                .build();

        AssignmentExtensionResponse res = service.rejectExtension(2L, 10L, 100L, req);

        assertEquals(AssignmentExtensionStatus.REJECTED, res.getStatus());
        assertEquals(AssignmentExtensionStatus.REJECTED, ext.getStatus());
        verify(notificationOutboxService).enqueue(eq(7L), eq(NotificationType.SYSTEM),
                eq("Yêu cầu gia hạn không được duyệt"), any(), eq("extension-rejected:100"), any());
    }

    @Test
    void teacherCanProactivelyGrantExtensionDirectly() {
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(
                Optional.of(CourseStudent.builder().status(CourseStudentStatus.ACTIVE).build()));
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));
        when(userRepository.findById(2L)).thenReturn(Optional.of(teacher));
        when(extensionRepository.findByAssignmentIdAndStudentId(50L, 7L)).thenReturn(Optional.empty());
        when(extensionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(courseMapper.toAssignmentExtensionResponse(any())).thenReturn(
                AssignmentExtensionResponse.builder().id(101L).status(AssignmentExtensionStatus.APPROVED).build());

        LocalDateTime newDeadline = assignment.getDeadlineAt().plusDays(4);
        TeacherGrantExtensionRequest req = TeacherGrantExtensionRequest.builder()
                .requestedDeadline(newDeadline)
                .reason("Proactively granted for sick leave")
                .build();

        AssignmentExtensionResponse res = service.grantExtensionByTeacher(2L, 10L, 50L, 7L, req);

        assertEquals(AssignmentExtensionStatus.APPROVED, res.getStatus());
        verify(notificationOutboxService).enqueue(eq(7L), eq(NotificationType.SYSTEM),
                eq("Bạn được gia hạn nộp bài"), any(), any(), any());
    }

    @Test
    void resolveEffectiveDeadlineReturnsApprovedExtensionDeadline() {
        LocalDateTime extDeadline = assignment.getDeadlineAt().plusDays(5);
        AssignmentExtension ext = AssignmentExtension.builder()
                .requestedDeadline(extDeadline)
                .status(AssignmentExtensionStatus.APPROVED)
                .build();

        when(extensionRepository.findByAssignmentIdAndStudentIdAndStatus(50L, 7L, AssignmentExtensionStatus.APPROVED))
                .thenReturn(Optional.of(ext));

        LocalDateTime effective = service.resolveEffectiveDeadline(50L, 7L, assignment.getDeadlineAt());

        assertEquals(extDeadline, effective);
    }
}
