package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.AssignmentRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AssignmentResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionStatsResponse;
import com.example.english_app.dto.response.classroom.AssignmentSummaryResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.StudentAssignmentFilter;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentExtensionRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceTest {
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private ClassroomMapper classroomMapper;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private CourseAccessService courseAccessService;
    @Mock private AssignmentSubmissionRepository submissionRepository;
    @Mock private AssignmentReferenceService referenceService;
    @Mock private VocabularyAssignmentService vocabularyAssignmentService;
    @Mock private AssignmentExtensionRepository extensionRepository;
    @Mock private com.example.english_app.service.subscription.PlanAccessService planAccessService;
    @org.mockito.Mock private com.example.english_app.service.notification.AnnouncementService announcementService;
    @InjectMocks private AssignmentService service;

    @Test
    void teacherListIncludesSubmissionStatsOfActiveStudents() {
        Course course = Course.builder().id(10L).build();
        Assignment first = assignment(3L, course);
        Assignment second = assignment(4L, course);
        Pageable pageable = PageRequest.of(0, 10);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(assignmentRepository.findAllByCourseIdWithKeyword(10L, null, pageable))
                .thenReturn(new PageImpl<>(List.of(first, second), pageable, 2));
        when(courseStudentRepository.countByCourseIdAndStatus(10L, ClassStudentStatus.ACTIVE)).thenReturn(5L);
        when(submissionRepository.countByAssignmentIdsAndStatus(List.of(3L, 4L), ClassStudentStatus.ACTIVE))
                .thenReturn(List.of(
                        count(3L, AssignmentSubmissionStatus.SUBMITTED, 1L),
                        count(3L, AssignmentSubmissionStatus.LATE, 1L),
                        // One of the two graded submissions came in after the deadline: it is still late.
                        count(3L, AssignmentSubmissionStatus.GRADED, 2L, 1L)));
        when(classroomMapper.toAssignmentResponse(any()))
                .thenAnswer(invocation -> AssignmentResponse.builder()
                        .id(invocation.<Assignment>getArgument(0).getId()).build());

        PageResponse<AssignmentResponse> page = service.getAssignmentsForTeacher(1L, 10L, null, pageable);

        verify(courseAccessService).requireCourseTeacher(1L, course);
        AssignmentSubmissionStatsResponse stats = page.getContent().get(0).getSubmissionStats();
        assertEquals(5L, stats.getActiveStudents());
        assertEquals(4L, stats.getSubmittedCount());
        assertEquals(2L, stats.getLateCount());
        assertEquals(2L, stats.getGradedCount());
        assertEquals(1L, stats.getNotSubmittedCount());
        AssignmentSubmissionStatsResponse empty = page.getContent().get(1).getSubmissionStats();
        assertEquals(0L, empty.getSubmittedCount());
        assertEquals(5L, empty.getNotSubmittedCount());
    }

    @Test
    void deleteAssignmentWithSubmissionsReturnsDedicatedConflict() {
        Course course = Course.builder().id(10L).build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment(3L, course)));
        when(submissionRepository.existsByAssignmentId(3L)).thenReturn(true);

        AppException error = assertThrows(AppException.class, () -> service.deleteAssignment(1L, 10L, 3L));

        assertEquals(ErrorCode.ASSIGNMENT_HAS_SUBMISSIONS, error.getErrorCode());
        verify(assignmentRepository, never()).delete(any());
    }

    @Test
    void changingTargetOfAssignmentWithSubmissionsIsRejected() {
        Course course = Course.builder().id(10L).build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment(3L, course)));
        when(submissionRepository.existsByAssignmentId(3L)).thenReturn(true);
        AssignmentRequest request = AssignmentRequest.builder().title("Updated")
                .moduleType(ModuleType.SPEAKING).refId(2L).build();

        AppException error = assertThrows(AppException.class, () -> service.updateAssignment(1L, 10L, 3L, request));

        assertEquals(ErrorCode.ASSIGNMENT_HAS_SUBMISSIONS, error.getErrorCode());
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void studentTodoListAttachesOwnSubmissionAndCourseName() {
        Course course = Course.builder().id(10L).name("Giao tiếp").build();
        Assignment open = assignment(3L, course);
        Pageable pageable = PageRequest.of(0, 20);
        AssignmentSubmission graded = AssignmentSubmission.builder().id(9L).assignment(open)
                .status(AssignmentSubmissionStatus.GRADED).score(java.math.BigDecimal.valueOf(85))
                .teacherCommentText("Tốt").build();
        when(planAccessService.attendablePlans(7L)).thenReturn(java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC));
        when(assignmentRepository.findForStudentBySubmissionStatus(eq(7L), eq(java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC)), any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(open), pageable, 1));
        when(submissionRepository.findAllByStudentIdAndAssignmentIdIn(7L, List.of(3L))).thenReturn(List.of(graded));
        when(classroomMapper.toAssignmentResponse(open)).thenReturn(AssignmentResponse.builder().id(3L).build());

        PageResponse<AssignmentResponse> page = service.getStudentAssignments(7L, StudentAssignmentFilter.GRADED, pageable);

        AssignmentResponse row = page.getContent().get(0);
        assertEquals("Giao tiếp", row.getCourseName());
        assertEquals(AssignmentSubmissionStatus.GRADED, row.getMySubmission().getStatus());
        assertEquals(0, java.math.BigDecimal.valueOf(85).compareTo(row.getMySubmission().getScore()));
        assertTrue(row.getMySubmission().isHasTeacherComment());
    }

    @Test
    void studentTodoFilterUsesNotSubmittedQuery() {
        Pageable pageable = PageRequest.of(0, 20);
        when(planAccessService.attendablePlans(7L)).thenReturn(java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC));
        when(assignmentRepository.findNotSubmittedForStudent(7L, java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC), pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

        PageResponse<AssignmentResponse> page = service.getStudentAssignments(7L, StudentAssignmentFilter.TODO, pageable);

        assertTrue(page.getContent().isEmpty());
        verify(submissionRepository, never()).findAllByStudentIdAndAssignmentIdIn(any(), any());
    }

    @Test
    void teacherSeesEveryAssignmentOfTheCourseWithTheStudentsSubmission() {
        Course course = Course.builder().id(10L).build();
        Assignment graded = assignment(3L, course);
        Assignment open = assignment(4L, course);
        Pageable pageable = PageRequest.of(0, 50);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L))
                .thenReturn(Optional.of(com.example.english_app.entity.classroom.CourseStudent.builder().build()));
        when(assignmentRepository.findAllByCourseIdWithKeyword(10L, null, pageable))
                .thenReturn(new PageImpl<>(List.of(graded, open), pageable, 2));
        when(submissionRepository.findAllByStudentIdAndAssignmentIdIn(7L, List.of(3L, 4L))).thenReturn(List.of(
                AssignmentSubmission.builder().id(20L).assignment(graded).status(AssignmentSubmissionStatus.GRADED)
                        .score(java.math.BigDecimal.valueOf(90)).build()));
        when(classroomMapper.toAssignmentResponse(any())).thenAnswer(invocation ->
                AssignmentResponse.builder().id(((Assignment) invocation.getArgument(0)).getId()).build());

        PageResponse<AssignmentResponse> page = service.getAssignmentsOfStudent(1L, 10L, 7L, pageable);

        verify(courseAccessService).requireTeacherOrAdmin(1L, course);
        assertEquals(2, page.getContent().size());
        assertEquals(java.math.BigDecimal.valueOf(90), page.getContent().get(0).getMySubmission().getScore());
        assertNull(page.getContent().get(1).getMySubmission());
    }

    @Test
    void assignmentsOfAStudentOutsideTheCourseAreRejected() {
        Course course = Course.builder().id(10L).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class,
                () -> service.getAssignmentsOfStudent(1L, 10L, 7L, PageRequest.of(0, 50)));

        assertEquals(ErrorCode.STUDENT_NOT_IN_COURSE, error.getErrorCode());
    }

    @Test
    void creatingVocabularyAssignmentFixesItsWords() {
        Course course = Course.builder().id(10L).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.createAssignment(1L, 10L, AssignmentRequest.builder().title("Travel")
                .moduleType(ModuleType.VOCABULARY).refId(4L).build());

        verify(vocabularyAssignmentService).fixWords(argThat(assignment -> assignment.getContentUpdatedAt() != null));
    }

    @Test
    void changingTopicFixesTheWordsAgainFromNow() {
        Course course = Course.builder().id(10L).build();
        Assignment assignment = assignment(3L, course);
        LocalDateTime givenAt = LocalDateTime.now().minusDays(3);
        assignment.setContentUpdatedAt(givenAt);
        assignment.setVocabularyIds(List.of(1L, 2L, 3L, 4L));
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.existsByAssignmentId(3L)).thenReturn(false);

        service.updateAssignment(1L, 10L, 3L, AssignmentRequest.builder().title("Food")
                .moduleType(ModuleType.VOCABULARY).refId(2L).build());

        verify(vocabularyAssignmentService).fixWords(assignment);
        assertTrue(assignment.getContentUpdatedAt().isAfter(givenAt));
        verify(announcementService).notifyPendingStudents(eq(assignment),
                eq(com.example.english_app.entity.enums.NotificationType.ASSIGNMENT), eq("Bài tập đã thay đổi"),
                org.mockito.ArgumentMatchers.contains("đổi nội dung"), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void movingTheDeadlineTellsTheStudentsWhoHaveNotSubmitted() {
        Course course = Course.builder().id(10L).build();
        Assignment assignment = assignment(3L, course);
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));

        service.updateAssignment(1L, 10L, 3L, AssignmentRequest.builder().title(assignment.getTitle())
                .moduleType(assignment.getModuleType()).refId(assignment.getRefId())
                .deadlineAt(LocalDateTime.of(2026, 11, 2, 20, 0)).build());

        verify(announcementService).notifyPendingStudents(eq(assignment),
                eq(com.example.english_app.entity.enums.NotificationType.ASSIGNMENT), eq("Bài tập đã thay đổi"),
                org.mockito.ArgumentMatchers.contains("20:00 02/11/2026"), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        // Submissions are sorted again into LATE / SUBMITTED against the new deadline.
        verify(submissionRepository).recomputeLateness(3L, LocalDateTime.of(2026, 11, 2, 20, 0));
    }

    @Test
    void renamingKeepsTheWordsAndTheirStart() {
        Course course = Course.builder().id(10L).build();
        Assignment assignment = assignment(3L, course);
        LocalDateTime givenAt = LocalDateTime.now().minusDays(3);
        assignment.setContentUpdatedAt(givenAt);
        assignment.setVocabularyIds(List.of(1L, 2L, 3L, 4L));
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));

        service.updateAssignment(1L, 10L, 3L, AssignmentRequest.builder().title("Renamed")
                .moduleType(ModuleType.VOCABULARY).refId(1L).build());

        verifyNoInteractions(vocabularyAssignmentService);
        assertEquals(givenAt, assignment.getContentUpdatedAt());
        assertEquals(List.of(1L, 2L, 3L, 4L), assignment.getVocabularyIds());
    }

    private Assignment assignment(Long id, Course course) {
        return Assignment.builder().id(id).course(course).title("Unit " + id)
                .moduleType(ModuleType.VOCABULARY).refId(1L).build();
    }

    @Test
    void summaryCountsEveryAssignmentOfTheCourse() {
        Course course = Course.builder().id(10L).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        Assignment open = Assignment.builder().id(3L).course(course).deadlineAt(LocalDateTime.now().plusDays(2)).build();
        Assignment overdue = Assignment.builder().id(4L).course(course).deadlineAt(LocalDateTime.now().minusDays(1)).build();
        Assignment noDeadline = Assignment.builder().id(5L).course(course).build();
        when(assignmentRepository.findAllByCourseId(10L)).thenReturn(List.of(open, overdue, noDeadline));
        when(courseStudentRepository.countByCourseIdAndStatus(10L, ClassStudentStatus.ACTIVE)).thenReturn(3L);
        when(submissionRepository.countByAssignmentIdsAndStatus(List.of(3L, 4L, 5L), ClassStudentStatus.ACTIVE))
                .thenReturn(List.of(count(3L, AssignmentSubmissionStatus.SUBMITTED, 1L),
                        count(3L, AssignmentSubmissionStatus.GRADED, 1L),
                        count(4L, AssignmentSubmissionStatus.LATE, 2L)));

        AssignmentSummaryResponse summary = service.summaryForTeacher(1L, 10L);

        assertEquals(3, summary.getTotal());
        assertEquals(2, summary.getOpen());
        assertEquals(3, summary.getActiveStudents());
        assertEquals(4, summary.getSubmitted());
        assertEquals(3, summary.getPendingGrading());
        assertEquals(9, summary.getExpected());
    }

    private AssignmentSubmissionRepository.SubmissionStatusCount count(Long assignmentId,
            AssignmentSubmissionStatus status, Long total) {
        return count(assignmentId, status, total, status == AssignmentSubmissionStatus.LATE ? total : 0L);
    }

    private AssignmentSubmissionRepository.SubmissionStatusCount count(Long assignmentId,
            AssignmentSubmissionStatus status, Long total, Long late) {
        return new AssignmentSubmissionRepository.SubmissionStatusCount() {
            @Override public Long getAssignmentId() { return assignmentId; }
            @Override public AssignmentSubmissionStatus getStatus() { return status; }
            @Override public Long getTotal() { return total; }
            @Override public Long getLate() { return late; }
        };
    }
}
