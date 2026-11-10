package com.example.english_app.service.classroom;

import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.dto.request.classroom.AssignmentSubmissionRequest;
import com.example.english_app.dto.request.classroom.GradeSubmissionRequest;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionDetailResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionResponse;
import com.example.english_app.dto.response.classroom.SubmissionResultResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import com.example.english_app.repository.classroom.AssignmentExtensionRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssignmentSubmissionServiceTest {
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository submissionRepository;
    @Mock private UserRepository userRepository;
    @Mock private ClassroomMapper classroomMapper;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private CourseAccessService courseAccessService;
    @Mock private AssignmentReferenceService referenceService;
    @Mock private VocabularyAssignmentService vocabularyAssignmentService;
    @Mock private LearningActivityEvents learningActivityEvents;
    @Mock private SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    @Mock private PronunciationPracticeLogRepository practiceRepository;
    @Mock private SpeakingSessionRepository sessionRepository;
    @Mock private AssignmentExtensionRepository extensionRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @InjectMocks private AssignmentSubmissionService service;

    @Test
    void submitRejectsAssignmentFromAnotherCourse() {
        Assignment assignment = assignment(3L, 10L);
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));

        AppException error = assertThrows(AppException.class, () -> service.submitAssignment(7L, 99L, 3L,
                AssignmentSubmissionRequest.builder().resultRefId(1L).build()));

        assertEquals(ErrorCode.ASSIGNMENT_NOT_FOUND, error.getErrorCode());
        verifyNoInteractions(userRepository, submissionRepository, courseAccessService);
    }

    @Test
    void submitAfterDeadlineMarksSubmissionLate() {
        Assignment assignment = assignment(3L, 10L);
        assignment.setDeadlineAt(LocalDateTime.now().minusMinutes(1));
        User student = User.builder().id(7L).build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.empty());
        when(submissionRepository.save(any(AssignmentSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(classroomMapper.toAssignmentSubmissionResponse(any())).thenReturn(AssignmentSubmissionResponse.builder().build());

        when(vocabularyAssignmentService.snapshot(eq(assignment), eq(7L), any())).thenReturn(SNAPSHOT);

        service.submitAssignment(7L, 10L, 3L, null);

        verify(courseAccessService).requireAlumniViewer(7L, assignment.getCourse());
        verify(submissionRepository).save(argThat(submission -> submission.getStatus() == AssignmentSubmissionStatus.LATE
                && submission.getResultSnapshot() == SNAPSHOT && submission.getResultRefId() == null));
        verify(referenceService, never()).validateResult(any(), any(), any());
    }

    @Test
    void endedCourseRejectsSubmitWithoutAnApprovedExtension() {
        Assignment assignment = assignment(3L, 10L);
        assignment.getCourse().setStatus(CourseStatus.ENDED);
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(extensionRepository.findByAssignmentIdAndStudentIdAndStatus(3L, 7L, AssignmentExtensionStatus.APPROVED))
                .thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.submitAssignment(7L, 10L, 3L, null));

        assertEquals(ErrorCode.COURSE_CLOSED, error.getErrorCode());
        verifyNoInteractions(submissionRepository);
    }

    @Test
    void endedCourseRejectsSubmitAfterTheApprovedExtensionExpired() {
        Assignment assignment = assignment(3L, 10L);
        assignment.getCourse().setStatus(CourseStatus.ENDED);
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(extensionRepository.findByAssignmentIdAndStudentIdAndStatus(3L, 7L, AssignmentExtensionStatus.APPROVED))
                .thenReturn(Optional.of(AssignmentExtension.builder().assignment(assignment)
                        .status(AssignmentExtensionStatus.APPROVED)
                        .requestedDeadline(LocalDateTime.now().minusMinutes(1)).build()));

        AppException error = assertThrows(AppException.class, () -> service.submitAssignment(7L, 10L, 3L, null));

        assertEquals(ErrorCode.COURSE_CLOSED, error.getErrorCode());
        verifyNoInteractions(submissionRepository);
    }

    @Test
    void endedCourseAcceptsSubmitWithinAnApprovedExtension() {
        Assignment assignment = assignment(3L, 10L);
        assignment.getCourse().setStatus(CourseStatus.ENDED);
        assignment.setDeadlineAt(LocalDateTime.now().minusDays(2));
        AssignmentExtension extension = AssignmentExtension.builder().assignment(assignment)
                .status(AssignmentExtensionStatus.APPROVED).requestedDeadline(LocalDateTime.now().plusDays(1)).build();
        User student = User.builder().id(7L).build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(extensionRepository.findByAssignmentIdAndStudentIdAndStatus(3L, 7L, AssignmentExtensionStatus.APPROVED))
                .thenReturn(Optional.of(extension));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.empty());
        when(submissionRepository.save(any(AssignmentSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(classroomMapper.toAssignmentSubmissionResponse(any())).thenReturn(AssignmentSubmissionResponse.builder().build());
        when(vocabularyAssignmentService.snapshot(eq(assignment), eq(7L), any())).thenReturn(SNAPSHOT);

        service.submitAssignment(7L, 10L, 3L, null);

        // The assignment deadline passed two days ago, but the personal extension makes this on time.
        verify(submissionRepository).save(argThat(submission -> submission.getStatus() != AssignmentSubmissionStatus.LATE));
    }

    @Test
    void submitNotifiesTheCourseTeacher() {
        Assignment assignment = assignment(3L, 10L);
        // Created by teacher 1; the course was handed over to teacher 2, who grades it now.
        assignment.setTeacher(User.builder().id(1L).build());
        assignment.getCourse().setTeacher(User.builder().id(2L).build());
        User student = User.builder().id(7L).fullName("Trần Thị Bình").build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.empty());
        when(submissionRepository.save(any(AssignmentSubmission.class))).thenAnswer(invocation -> {
            AssignmentSubmission saved = invocation.getArgument(0);
            saved.setId(5L);
            return saved;
        });
        when(classroomMapper.toAssignmentSubmissionResponse(any())).thenReturn(AssignmentSubmissionResponse.builder().build());
        when(vocabularyAssignmentService.snapshot(eq(assignment), eq(7L), any())).thenReturn(SNAPSHOT);

        service.submitAssignment(7L, 10L, 3L, null);

        verify(notificationOutboxService).enqueue(eq(2L), eq(com.example.english_app.entity.enums.NotificationType.ASSIGNMENT),
                eq("Bài nộp mới"), argThat(body -> body.contains("Trần Thị Bình")), argThat(key -> key.startsWith("submission-received:5:")),
                argThat(target -> "SUBMISSION".equals(target.path("route").asText())
                        && target.path("courseId").asLong() == 10L && target.path("assignmentId").asLong() == 3L
                        && target.path("submissionId").asLong() == 5L));
    }

    @Test
    void gradePersistsAudioAndEnqueuesIdempotentEvent() {
        Assignment assignment = assignment(3L, 10L);
        AssignmentSubmission submission = AssignmentSubmission.builder().id(4L).assignment(assignment)
                .student(User.builder().id(7L).build()).status(AssignmentSubmissionStatus.SUBMITTED).build();
        GradeSubmissionRequest request = GradeSubmissionRequest.builder().score(new BigDecimal("90"))
                .status(AssignmentSubmissionStatus.GRADED).teacherAudioCommentUrl("https://audio.test/comment.mp3").build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(submission));
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).fullName("Teacher").build()));
        when(submissionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(classroomMapper.toAssignmentSubmissionResponse(any())).thenReturn(AssignmentSubmissionResponse.builder().build());

        service.gradeSubmission(1L, 10L, 3L, 4L, request);

        assertEquals("https://audio.test/comment.mp3", submission.getTeacherAudioCommentUrl());
        assertEquals(AssignmentSubmissionStatus.GRADED, submission.getStatus());
        verify(notificationOutboxService).enqueue(eq(7L), any(), any(), any(), eq("submission-graded:4:1"),
                argThat(target -> "ASSIGNMENT".equals(target.path("route").asText())
                        && target.path("assignmentId").asLong() == 3L));
        verify(learningActivityEvents).assignmentGraded(submission);
    }

    @Test
    void teacherCanReviseGradeAndEachRevisionHasItsOwnNotificationKey() {
        Assignment assignment = assignment(3L,10L);
        AssignmentSubmission submission = AssignmentSubmission.builder().id(4L).assignment(assignment)
                .student(User.builder().id(7L).build()).status(AssignmentSubmissionStatus.GRADED).gradingRevision(1L).build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(submission));
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).fullName("Teacher").build()));
        when(submissionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.gradeSubmission(1L,10L,3L,4L,GradeSubmissionRequest.builder()
                .status(AssignmentSubmissionStatus.GRADED).score(new BigDecimal("95")).build());
        assertEquals(new BigDecimal("95"),submission.getScore());
        assertEquals(2L,submission.getGradingRevision());
        verify(notificationOutboxService).enqueue(eq(7L),any(),any(),any(),eq("submission-graded:4:2"),any());
    }

    @Test
    void savingAnUnchangedGradeAgainNotifiesNobody() {
        Assignment assignment = assignment(3L, 10L);
        AssignmentSubmission submission = AssignmentSubmission.builder().id(4L).assignment(assignment)
                .student(User.builder().id(7L).build()).status(AssignmentSubmissionStatus.GRADED)
                .score(new BigDecimal("90.0")).teacherCommentText("Tốt").gradingRevision(1L).build();
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(submission));

        service.gradeSubmission(1L, 10L, 3L, 4L, GradeSubmissionRequest.builder()
                .status(AssignmentSubmissionStatus.GRADED).score(new BigDecimal("90")).teacherCommentText("Tốt ").build());

        assertEquals(1L, submission.getGradingRevision());
        verify(submissionRepository, never()).save(any());
        verify(learningActivityEvents, never()).assignmentGraded(any());
        verify(notificationOutboxService, never()).enqueue(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listSubmissionsFiltersByStatusWhenRequested() {
        Assignment assignment = assignment(3L, 10L);
        Pageable pageable = PageRequest.of(0, 10);
        when(assignmentRepository.findById(3L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findOfActiveStudents(3L, AssignmentSubmissionStatus.LATE, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        service.getSubmissionsByAssignment(1L, 10L, 3L, AssignmentSubmissionStatus.LATE, pageable);

        verify(courseAccessService).requireCourseTeacher(1L, assignment.getCourse());
        verify(submissionRepository).findOfActiveStudents(3L, AssignmentSubmissionStatus.LATE, pageable);
    }

    @Test
    void submissionDetailRejectsSubmissionFromAnotherAssignment() {
        AssignmentSubmission submission = AssignmentSubmission.builder().id(4L).assignment(assignment(5L, 10L))
                .student(User.builder().id(7L).build()).build();
        when(submissionRepository.findById(4L)).thenReturn(Optional.of(submission));

        AppException error = assertThrows(AppException.class, () -> service.getSubmissionDetail(1L, 10L, 3L, 4L));

        assertEquals(ErrorCode.SUBMISSION_NOT_FOUND, error.getErrorCode());
        verifyNoInteractions(courseAccessService, referenceService);
    }

    @Test
    void submissionDetailIncludesLearningResult() {
        Assignment assignment = assignment(3L, 10L);
        AssignmentSubmission submission = AssignmentSubmission.builder().id(4L).assignment(assignment)
                .student(User.builder().id(7L).build()).resultRefId(8L).build();
        SubmissionResultResponse result = SubmissionResultResponse.builder()
                .moduleType(ModuleType.VOCABULARY).resultId(8L).overallScore(80).build();
        when(submissionRepository.findById(4L)).thenReturn(Optional.of(submission));
        when(referenceService.describeResult(submission)).thenReturn(Optional.of(result));
        when(classroomMapper.toAssignmentSubmissionResponse(submission))
                .thenReturn(AssignmentSubmissionResponse.builder().id(4L).build());

        AssignmentSubmissionDetailResponse detail = service.getSubmissionDetail(1L, 10L, 3L, 4L);

        verify(courseAccessService).requireCourseTeacher(1L, assignment.getCourse());
        assertEquals(4L, detail.getSubmission().getId());
        assertSame(result, detail.getResult());
    }

    @Test
    void mySubmissionHidesScoreUntilGraded() {
        Assignment assignment = assignment(3L, 10L);
        AssignmentSubmission submission = AssignmentSubmission.builder().id(4L).assignment(assignment)
                .student(User.builder().id(7L).build()).resultRefId(8L).status(AssignmentSubmissionStatus.SUBMITTED)
                .score(BigDecimal.TEN).teacherCommentText("draft").build();
        when(assignmentRepository.findById(3L)).thenReturn(Optional.of(assignment));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.of(submission));
        when(classroomMapper.toAssignmentSubmissionResponse(submission)).thenReturn(AssignmentSubmissionResponse.builder()
                .id(4L).status(AssignmentSubmissionStatus.SUBMITTED).score(BigDecimal.TEN).teacherCommentText("draft").build());
        when(referenceService.describeResult(submission)).thenReturn(Optional.empty());

        AssignmentSubmissionDetailResponse detail = service.getMySubmission(7L, 10L, 3L);

        verify(courseAccessService).requireAlumniViewer(7L, assignment.getCourse());
        assertEquals(4L, detail.getSubmission().getId());
        assertNull(detail.getSubmission().getScore());
        assertNull(detail.getSubmission().getTeacherCommentText());
    }

    @Test
    void mySubmissionIsHiddenOnceThePlanNoLongerCoversTheCourse() {
        Assignment assignment = assignment(3L, 10L);
        when(assignmentRepository.findById(3L)).thenReturn(Optional.of(assignment));
        doThrow(ErrorCode.STUDENT_PLAN_TOO_LOW.toException())
                .when(courseAccessService).requireAlumniViewer(7L, assignment.getCourse());

        AppException error = assertThrows(AppException.class, () -> service.getMySubmission(7L, 10L, 3L));

        assertEquals(ErrorCode.STUDENT_PLAN_TOO_LOW, error.getErrorCode());
        verify(submissionRepository, never()).findByAssignmentIdAndStudentId(3L, 7L);
    }

    @Test
    void mySubmissionIsNotFoundBeforeSubmitting() {
        when(assignmentRepository.findById(3L)).thenReturn(Optional.of(assignment(3L, 10L)));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.getMySubmission(7L, 10L, 3L));

        assertEquals(ErrorCode.SUBMISSION_NOT_FOUND, error.getErrorCode());
    }

    @Test
    void pronunciationSubmissionStillNeedsItsResult() {
        Assignment assignment = assignment(3L, 10L);
        assignment.setModuleType(ModuleType.PRONUNCIATION);
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.empty());
        when(submissionRepository.save(any(AssignmentSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.submitAssignment(7L, 10L, 3L, AssignmentSubmissionRequest.builder().resultRefId(8L).build());

        verify(referenceService).validateResult(assignment, 7L, 8L);
        verify(submissionRepository).save(argThat(submission -> submission.getResultRefId().equals(8L)
                && submission.getResultSnapshot() == null));
        verifyNoInteractions(vocabularyAssignmentService);
    }

    @Test
    void skillExerciseSubmissionIsGradedAtOnceWithTheAttemptScore() {
        Assignment assignment = assignment(3L, 10L);
        assignment.setModuleType(ModuleType.READING);
        assignment.setRefId(12L);
        assignment.setDeadlineAt(LocalDateTime.now().minusMinutes(1));
        // Created by teacher 1; the course was handed over to teacher 2, who grades it now.
        assignment.setTeacher(User.builder().id(1L).build());
        assignment.getCourse().setTeacher(User.builder().id(2L).build());
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).fullName("Binh").build()));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.empty());
        when(submissionRepository.save(any(AssignmentSubmission.class))).thenAnswer(invocation -> {
            AssignmentSubmission saved = invocation.getArgument(0);
            saved.setId(5L);
            return saved;
        });
        when(skillExerciseAttemptRepository.findById(501L)).thenReturn(Optional.of(
                SkillExerciseAttempt.builder().id(501L).score((short) 67).build()));
        when(classroomMapper.toAssignmentSubmissionResponse(any())).thenReturn(AssignmentSubmissionResponse.builder().build());

        service.submitAssignment(7L, 10L, 3L, AssignmentSubmissionRequest.builder().resultRefId(501L).build());

        verify(referenceService).validateResult(assignment, 7L, 501L);
        verify(learningActivityEvents).assignmentGraded(argThat(submission ->
                submission.getStatus() == AssignmentSubmissionStatus.GRADED
                        && submission.getScore().compareTo(BigDecimal.valueOf(67)) == 0
                        && submission.getGradingRevision() == 1L
                        && submission.getResultRefId() == 501L));
        // The teacher still learns it came in after the deadline.
        verify(notificationOutboxService).enqueue(eq(2L), any(), eq("Bài nộp trễ"), any(), any(), any());
    }

    @Test
    void gradedSkillExerciseCannotBeResubmitted() {
        Assignment assignment = assignment(3L, 10L);
        assignment.setModuleType(ModuleType.GRAMMAR);
        when(assignmentRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(assignment));
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).build()));
        when(submissionRepository.findByAssignmentIdAndStudentId(3L, 7L)).thenReturn(Optional.of(
                AssignmentSubmission.builder().id(5L).status(AssignmentSubmissionStatus.GRADED).build()));

        AppException error = assertThrows(AppException.class, () -> service.submitAssignment(7L, 10L, 3L,
                AssignmentSubmissionRequest.builder().resultRefId(502L).build()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verify(learningActivityEvents, never()).assignmentGraded(any());
    }

    private static final com.fasterxml.jackson.databind.JsonNode SNAPSHOT =
            new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode().put("wordCount", 4);

    private Assignment assignment(Long assignmentId, Long courseId) {
        return Assignment.builder().id(assignmentId).moduleType(ModuleType.VOCABULARY).refId(1L)
                .title("Unit test").course(Course.builder().id(courseId).isActive(true).build()).build();
    }
}
