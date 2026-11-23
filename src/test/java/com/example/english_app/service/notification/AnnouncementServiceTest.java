package com.example.english_app.service.notification;

import com.example.english_app.dto.request.AnnouncementRequest;
import com.example.english_app.dto.response.AnnouncementResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.notification.Announcement;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.notification.AnnouncementRepository;
import com.example.english_app.repository.notification.NotificationOutboxRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnnouncementServiceTest {

    private final AnnouncementRepository announcementRepository = mock(AnnouncementRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CourseRepository courseRepository = mock(CourseRepository.class);
    private final CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
    private final AssignmentRepository assignmentRepository = mock(AssignmentRepository.class);
    private final AssignmentSubmissionRepository submissionRepository = mock(AssignmentSubmissionRepository.class);
    private final CourseAccessService courseAccessService = mock(CourseAccessService.class);
    private final NotificationOutboxService outboxService = mock(NotificationOutboxService.class);
    private final com.example.english_app.service.subscription.PlanAccessService planAccessService =
            mock(com.example.english_app.service.subscription.PlanAccessService.class);
    private final AnnouncementService service = new AnnouncementService(announcementRepository, userRepository,
            courseRepository, courseStudentRepository, assignmentRepository, submissionRepository,
            courseAccessService, outboxService, planAccessService);

    private final User admin = user(1L, Role.ADMIN);
    private final User teacher = user(2L, Role.TEACHER);
    private final User lan = user(10L, Role.STUDENT);
    private final User minh = user(11L, Role.STUDENT);
    private final Course course = Course.builder().id(5L).name("IELTS A2").teacher(teacher).build();

    @BeforeEach
    void setUp() {
        when(outboxService.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(teacher));
        when(courseRepository.findById(5L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findWithStudentByCourseIdAndStatus(5L, ClassStudentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(lan), enrollment(minh)));
        when(announcementRepository.save(any())).thenAnswer(invocation -> {
            Announcement announcement = invocation.getArgument(0);
            return Announcement.builder().id(99L).sender(announcement.getSender()).kind(announcement.getKind())
                    .audience(announcement.getAudience()).course(announcement.getCourse())
                    .assignment(announcement.getAssignment()).title(announcement.getTitle())
                    .body(announcement.getBody()).recipientCount(announcement.getRecipientCount()).build();
        });
    }

    @Test
    void teacherAnnouncesToTheActiveStudentsOfTheirCourse() {
        AnnouncementResponse sent = service.send(2L,
                new AnnouncementRequest(Announcement.Audience.COURSE, 5L, " Nghỉ học thứ Sáu ", "Khóa học nghỉ 1 buổi."));

        assertThat(sent.recipientCount()).isEqualTo(2);
        assertThat(sent.kind()).isEqualTo(Announcement.Kind.ANNOUNCEMENT);
        assertThat(sent.courseName()).isEqualTo("IELTS A2");
        verify(courseAccessService).requireTeacherOrAdmin(2L, course);
        verify(outboxService).enqueue(eq(10L), eq(NotificationType.ANNOUNCEMENT), eq("Nghỉ học thứ Sáu"),
                eq("Khóa học nghỉ 1 buổi."), eq("announcement:99:10"), argThat(target -> "COURSE".equals(target.path("route").asText())
                        && target.path("courseId").asLong() == 5L));
        verify(outboxService).enqueue(eq(11L), eq(NotificationType.ANNOUNCEMENT), eq("Nghỉ học thứ Sáu"),
                eq("Khóa học nghỉ 1 buổi."), eq("announcement:99:11"), any());
    }

    @Test
    void teacherCannotAnnounceToEveryone() {
        assertThatThrownBy(() -> service.send(2L,
                new AnnouncementRequest(Announcement.Audience.ALL_STUDENTS, null, "Sự kiện", "Nội dung")))
                .isInstanceOfSatisfying(AppException.class, exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(ErrorCode.ANNOUNCEMENT_AUDIENCE_NOT_ALLOWED));

        verify(announcementRepository, never()).save(any());
    }

    @Test
    void teacherCannotAnnounceToAnotherTeachersCourse() {
        doThrow(ErrorCode.COURSE_ACCESS_DENIED.toException()).when(courseAccessService).requireTeacherOrAdmin(2L, course);

        assertThatThrownBy(() -> service.send(2L,
                new AnnouncementRequest(Announcement.Audience.COURSE, 5L, "Sự kiện", "Nội dung")))
                .isInstanceOfSatisfying(AppException.class, exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(ErrorCode.COURSE_ACCESS_DENIED));

        verify(outboxService, never()).enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void adminAnnouncesToEveryoneButThemselves() {
        when(userRepository.findActiveIdsByRole(Role.STUDENT)).thenReturn(List.of(10L, 11L));
        when(userRepository.findActiveIdsByRole(Role.TEACHER)).thenReturn(List.of(2L));
        when(userRepository.findActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(1L));

        AnnouncementResponse sent = service.send(1L,
                new AnnouncementRequest(Announcement.Audience.ALL_USERS, null, "Bảo trì", "Hệ thống bảo trì tối nay."));

        assertThat(sent.recipientCount()).isEqualTo(3);
        verify(outboxService, never()).enqueue(eq(1L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void remindsOnlyTheStudentsWhoHaveNotSubmitted() {
        Assignment assignment = assignment(LocalDateTime.now().plusDays(1));
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findSubmitters(List.of(7L))).thenReturn(List.of(new com.example.english_app.repository.classroom.AssignmentSubmissionRepository.Submitter(7L, 10L)));

        AnnouncementResponse.ReminderResult result = service.remind(2L,
                new AnnouncementRequest.Reminder(7L, null, "Cố lên nhé"));

        assertThat(result.remindedCount()).isEqualTo(1);
        assertThat(result.skippedCount()).isZero();
        assertThat(result.announcement().kind()).isEqualTo(Announcement.Kind.ASSIGNMENT_REMINDER);
        assertThat(result.announcement().audience()).isEqualTo(Announcement.Audience.COURSE);
        verify(outboxService).enqueue(eq(11L), eq(NotificationType.ASSIGNMENT_DUE), eq("Nhắc nộp bài: Unit 3"),
                contains("Lời nhắn: Cố lên nhé"), startsWith("assignment-reminder:7:11:"),
                argThat(target -> "ASSIGNMENT".equals(target.path("route").asText())
                        && target.path("assignmentId").asLong() == 7L));
        verify(outboxService, never()).enqueue(eq(10L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void aStudentRemindedThisHourIsSkipped() {
        Assignment assignment = assignment(null);
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findSubmitters(List.of(7L))).thenReturn(List.of());
        // Already queued this hour: the outbox does not queue it again.
        when(outboxService.enqueue(eq(10L), any(), anyString(), anyString(), startsWith("assignment-reminder:7:10:"), any()))
                .thenReturn(false);

        AnnouncementResponse.ReminderResult result = service.remind(2L, new AnnouncementRequest.Reminder(7L, List.of(10L), null));

        assertThat(result.remindedCount()).isZero();
        assertThat(result.skippedCount()).isEqualTo(1);
        assertThat(result.announcement()).isNull();
        verify(announcementRepository, never()).save(any());
    }

    @Test
    void remindingWhenEveryoneSubmittedIsRejected() {
        Assignment assignment = assignment(null);
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findSubmitters(List.of(7L))).thenReturn(List.of(
                new com.example.english_app.repository.classroom.AssignmentSubmissionRepository.Submitter(7L, 10L), new com.example.english_app.repository.classroom.AssignmentSubmissionRepository.Submitter(7L, 11L)));

        assertThatThrownBy(() -> service.remind(2L, new AnnouncementRequest.Reminder(7L, null, null)))
                .isInstanceOfSatisfying(AppException.class, exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(ErrorCode.ANNOUNCEMENT_NO_RECIPIENTS));
    }

    @Test
    void listsTheCourseAssignmentsWithHowManyStudentsStillHaveToSubmit() {
        Assignment open = assignment(LocalDateTime.now().plusDays(2));
        when(assignmentRepository.findAllByCourseId(5L)).thenReturn(List.of(open));
        when(submissionRepository.findSubmitters(List.of(7L))).thenReturn(List.of(new com.example.english_app.repository.classroom.AssignmentSubmissionRepository.Submitter(7L, 11L)));

        assertThat(service.courseAssignments(2L, 5L)).singleElement()
                .satisfies(item -> {
                    assertThat(item.title()).isEqualTo("Unit 3");
                    assertThat(item.pendingCount()).isEqualTo(1);
                });
        verify(courseAccessService).requireTeacherOrAdmin(2L, course);
    }

    private Assignment assignment(LocalDateTime deadline) {
        return Assignment.builder().id(7L).course(course).teacher(teacher).title("Unit 3").deadlineAt(deadline).build();
    }

    private static CourseStudent enrollment(User student) {
        return CourseStudent.builder().student(student).status(ClassStudentStatus.ACTIVE).build();
    }

    private static User user(Long id, Role role) {
        return User.builder().id(id).email(id + "@example.com").fullName("User " + id).role(role).isActive(true).build();
    }
}
