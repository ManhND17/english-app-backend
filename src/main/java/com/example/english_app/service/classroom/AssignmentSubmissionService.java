package com.example.english_app.service.classroom;

import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.repository.classroom.AssignmentExtensionRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.dto.request.classroom.AssignmentSubmissionRequest;
import com.example.english_app.dto.request.classroom.GradeSubmissionRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionDetailResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.entity.enums.NotificationType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentSubmissionService {
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final UserRepository userRepository;
    private final ClassroomMapper classroomMapper;
    private final NotificationOutboxService notificationOutboxService;
    private final CourseAccessService courseAccessService;
    private final AssignmentReferenceService referenceService;
    private final VocabularyAssignmentService vocabularyAssignmentService;
    private final LearningActivityEvents learningActivityEvents;
    private final SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    private final PronunciationPracticeLogRepository practiceRepository;
    private final SpeakingSessionRepository sessionRepository;
    private final AssignmentExtensionRepository extensionRepository;
    private final CourseStudentRepository courseStudentRepository;

    @Transactional
    public AssignmentSubmissionResponse submitAssignment(Long studentId, Long courseId, Long assignmentId,
            AssignmentSubmissionRequest request) {
        Assignment assignment = assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(ErrorCode.ASSIGNMENT_NOT_FOUND::toException);
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        LocalDateTime now = LocalDateTime.now();
        if (assignment.getCourse().getStatus() == CourseStatus.ENDED) {
            AssignmentExtension approvedExt = extensionRepository
                    .findByAssignmentIdAndStudentIdAndStatus(assignmentId, studentId, AssignmentExtensionStatus.APPROVED)
                    .orElse(null);
            if (approvedExt == null || approvedExt.getRequestedDeadline() == null || now.isAfter(approvedExt.getRequestedDeadline())) {
                throw ErrorCode.COURSE_CLOSED.toException();
            }
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        courseAccessService.requireAlumniViewer(student.getId(), assignment.getCourse());
        if (!assignment.isOpenAt(LocalDateTime.now())) {
            // Not open yet: to the student it does not exist.
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        // A vocabulary assignment is submitted as a whole word list; the others submit one learning result.
        boolean wordList = assignment.getModuleType() == ModuleType.VOCABULARY;
        Long resultRefId = request == null ? null : request.getResultRefId();
        if (!wordList) {
            referenceService.validateResult(assignment, studentId, resultRefId);
        }

        AssignmentSubmission submission = submissionRepository.findByAssignmentIdAndStudentId(assignmentId, studentId)
                .orElse(AssignmentSubmission.builder()
                        .assignment(assignment)
                        .student(student)
                        .build());

        if (submission.getId() != null && submission.getStatus() == AssignmentSubmissionStatus.GRADED) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }

        LocalDateTime submittedAt = LocalDateTime.now();
        JsonNode vocabSnapshot = null;
        if (wordList) {
            vocabSnapshot = vocabularyAssignmentService.snapshot(assignment, studentId, submittedAt);
            submission.setResultSnapshot(vocabSnapshot);
            submission.setResultRefId(null);
        } else {
            submission.setResultRefId(resultRefId);
        }

        // 1. Resolve effective deadline (approved personal extension takes precedence over assignment deadline)
        LocalDateTime effectiveDeadline = extensionRepository
                .findByAssignmentIdAndStudentIdAndStatus(assignmentId, studentId, AssignmentExtensionStatus.APPROVED)
                .map(AssignmentExtension::getRequestedDeadline)
                .orElse(assignment.getDeadlineAt());

        // 2. Resolve activity date vs student enrollment date for late flag (weekly_course_design §6.4 & §6.5)
        boolean pastEffectiveDeadline = effectiveDeadline != null && submittedAt.isAfter(effectiveDeadline);
        boolean late;
        if (pastEffectiveDeadline) {
            late = true;
        } else if (assignment.getAvailableFrom() != null) {
            LocalDate activityDate = assignment.getAvailableFrom().toLocalDate();
            LocalDate studentJoinedDate = courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                    .map(CourseStudent::getJoinedAt)
                    .map(LocalDateTime::toLocalDate)
                    .orElse(null);
            if (studentJoinedDate != null) {
                boolean joinedLateInWeek = studentJoinedDate.getDayOfWeek().getValue() >= 5;
                if (activityDate.isBefore(studentJoinedDate)
                        || (joinedLateInWeek && !submittedAt.toLocalDate().isAfter(studentJoinedDate.plusDays(7)))) {
                    late = false;
                } else {
                    late = submittedAt.toLocalDate().isAfter(activityDate);
                }
            } else {
                late = submittedAt.toLocalDate().isAfter(activityDate);
            }
        } else {
            late = false;
        }
        submission.setLate(late);
        submission.setSubmittedAt(submittedAt);

        // 3. Compute auto-grade across all module types
        BigDecimal autoScore = calculateAutoScore(assignment, resultRefId, vocabSnapshot);
        submission.setAutoScore(autoScore);
        if (submission.getScore() == null || submission.getScoreOverriddenBy() == null) {
            submission.setScore(autoScore);
        }

        if (pastEffectiveDeadline && autoScore == null) {
            submission.setStatus(AssignmentSubmissionStatus.LATE);
        } else {
            submission.setStatus(autoScore != null ? AssignmentSubmissionStatus.GRADED : AssignmentSubmissionStatus.SUBMITTED);
        }

        if (autoScore != null) {
            submission.setGradedAt(submittedAt);
            submission.setGradingRevision(submission.getGradingRevision() + 1);
        }

        AssignmentSubmission saved = submissionRepository.save(submission);
        if (autoScore != null) {
            learningActivityEvents.assignmentGraded(saved);
        }

        // The course's current teacher grades it (assignment.teacher is whoever created it, maybe replaced since).
        User grader = assignment.getCourse().getTeacher();
        if (grader != null) {
            notificationOutboxService.enqueue(grader.getId(), NotificationType.ASSIGNMENT,
                    late ? "Bài nộp trễ" : "Bài nộp mới",
                    student.getFullName() + " đã nộp bài \"" + assignment.getTitle() + "\"" + (late ? " (sau ngày dự kiến của lộ trình)." : "."),
                    "submission-received:" + saved.getId() + ":" + submittedAt,
                    submissionTarget(assignment, saved));
        }
        return classroomMapper.toAssignmentSubmissionResponse(saved);
    }

    private BigDecimal calculateAutoScore(Assignment assignment, Long resultRefId, JsonNode vocabSnapshot) {
        ModuleType moduleType = assignment.getModuleType();
        if (moduleType == null) {
            return null;
        }
        if (moduleType.isSkillExercise() && resultRefId != null) {
            return skillExerciseAttemptRepository.findById(resultRefId)
                    .map(attempt -> BigDecimal.valueOf(attempt.getScore()))
                    .orElse(null);
        }
        if (moduleType == ModuleType.PRONUNCIATION && resultRefId != null) {
            return practiceRepository.findById(resultRefId)
                    .map(log -> BigDecimal.valueOf(log.getOverallScore()))
                    .orElse(null);
        }
        if (moduleType == ModuleType.SPEAKING && resultRefId != null) {
            return sessionRepository.findById(resultRefId)
                    .map(session -> {
                        int count = 0;
                        double sum = 0.0;
                        if (session.getTaskCompletionScore() != null) { sum += session.getTaskCompletionScore(); count++; }
                        if (session.getFluencyScore() != null) { sum += session.getFluencyScore(); count++; }
                        if (session.getIntonationScore() != null) { sum += session.getIntonationScore(); count++; }
                        if (count > 0) {
                            return BigDecimal.valueOf(Math.round((sum / count) * 100.0) / 100.0);
                        }
                        return null;
                    })
                    .orElse(null);
        }
        if (moduleType == ModuleType.VOCABULARY) {
            return null;
        }
        return null;
    }

    /** The notification target of one submission: the web opens it on the grading page. */
    static ObjectNode submissionTarget(Assignment assignment, AssignmentSubmission submission) {
        return NotificationOutboxService.target("SUBMISSION", "courseId", assignment.getCourse().getId(),
                "assignmentId", assignment.getId(), "submissionId", submission.getId());
    }

    @Transactional
    public AssignmentSubmissionResponse gradeSubmission(Long teacherId, Long courseId, Long assignmentId,
            Long submissionId, GradeSubmissionRequest request) {
        assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(ErrorCode.ASSIGNMENT_NOT_FOUND::toException);
        AssignmentSubmission submission = submissionRepository.findByIdForUpdate(submissionId)
                .orElseThrow(ErrorCode.SUBMISSION_NOT_FOUND::toException);
        if (!submission.getAssignment().getId().equals(assignmentId)
                || !submission.getAssignment().getCourse().getId().equals(courseId)) {
            throw ErrorCode.SUBMISSION_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, submission.getAssignment().getCourse());

        BigDecimal overrideScore = request.getScore();
        if (overrideScore != null && (overrideScore.signum() < 0 || overrideScore.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }

        // Saving a grade again without changing it is not a new grading: no revision, event or notification.
        if (submission.getStatus() == AssignmentSubmissionStatus.GRADED && unchanged(submission, request)) {
            return classroomMapper.toAssignmentSubmissionResponse(submission);
        }

        User teacher = userRepository.findById(teacherId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        LocalDateTime now = LocalDateTime.now();

        boolean scoreChanged = overrideScore != null
                && (submission.getScore() == null || submission.getScore().compareTo(overrideScore) != 0);

        if (scoreChanged) {
            submission.setScore(overrideScore);
            submission.setScoreOverriddenBy(teacher);
            submission.setScoreOverriddenAt(now);
        } else if (submission.getScore() == null) {
            submission.setScore(submission.getAutoScore());
        }

        submission.setGradingRevision(submission.getGradingRevision() + 1);
        submission.setTeacherCommentText(request.getTeacherCommentText());
        submission.setTeacherAudioCommentUrl(request.getTeacherAudioCommentUrl());
        submission.setStatus(AssignmentSubmissionStatus.GRADED);
        submission.setCommentedAt(now);
        submission.setGradedAt(now);

        AssignmentSubmission savedSubmission = submissionRepository.save(submission);
        learningActivityEvents.assignmentGraded(savedSubmission);

        String notifBody = scoreChanged
                ? "Giáo viên đã cập nhật điểm cho bài tập \"" + savedSubmission.getAssignment().getTitle() + "\"."
                : "Giáo viên đã nhận xét bài tập \"" + savedSubmission.getAssignment().getTitle() + "\".";

        notificationOutboxService.enqueue(savedSubmission.getStudent().getId(), NotificationType.GRADE,
            "Điểm bài tập",
            notifBody,
            "submission-graded:" + savedSubmission.getId() + ":" + savedSubmission.getGradingRevision(),
            NotificationOutboxService.assignmentTarget(savedSubmission.getAssignment()));

        return classroomMapper.toAssignmentSubmissionResponse(savedSubmission);
    }

    private static boolean unchanged(AssignmentSubmission submission, GradeSubmissionRequest request) {
        return submission.getScore() != null && submission.getScore().compareTo(request.getScore()) == 0
                && Objects.equals(blankToNull(submission.getTeacherCommentText()), blankToNull(request.getTeacherCommentText()))
                && Objects.equals(blankToNull(submission.getTeacherAudioCommentUrl()),
                        blankToNull(request.getTeacherAudioCommentUrl()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public PageResponse<AssignmentSubmissionResponse> getSubmissionsByAssignment(Long teacherId, Long courseId,
            Long assignmentId, AssignmentSubmissionStatus status, Pageable pageable) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());
        // Only students still in the class, so the list matches the submitted / graded counts.
        Page<AssignmentSubmission> pageResult = submissionRepository.findOfActiveStudents(assignmentId, status, pageable);
        List<AssignmentSubmissionResponse> content = pageResult.getContent().stream()
                .map(classroomMapper::toAssignmentSubmissionResponse)
                .collect(Collectors.toList());
        return PageResponse.of(pageResult, content);
    }

    public AssignmentSubmissionDetailResponse getSubmissionDetail(Long teacherId, Long courseId, Long assignmentId,
            Long submissionId) {
        AssignmentSubmission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> ErrorCode.SUBMISSION_NOT_FOUND.toException());
        Assignment assignment = submission.getAssignment();
        if (!assignment.getId().equals(assignmentId) || !assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.SUBMISSION_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());
        return AssignmentSubmissionDetailResponse.builder()
                .submission(classroomMapper.toAssignmentSubmissionResponse(submission))
                .result(referenceService.describeResult(submission).orElse(null))
                .build();
    }

    /** The student's own submission with the learning result behind it; teacher score/comments only once GRADED. */
    public AssignmentSubmissionDetailResponse getMySubmission(Long studentId, Long courseId, Long assignmentId) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        courseAccessService.requireAlumniViewer(studentId, assignment.getCourse());
        AssignmentSubmission submission = submissionRepository.findByAssignmentIdAndStudentId(assignmentId, studentId)
                .orElseThrow(() -> ErrorCode.SUBMISSION_NOT_FOUND.toException());
        AssignmentSubmissionResponse response = classroomMapper.toAssignmentSubmissionResponse(submission);
        if (submission.getStatus() != AssignmentSubmissionStatus.GRADED) {
            response.setScore(null);
            response.setTeacherCommentText(null);
            response.setTeacherAudioCommentUrl(null);
            response.setCommentedAt(null);
        }
        return AssignmentSubmissionDetailResponse.builder()
                .submission(response)
                .result(referenceService.describeResult(submission).orElse(null))
                .build();
    }

    public PageResponse<AssignmentSubmissionResponse> getSubmissionsByStudent(Long studentId, Pageable pageable) {
        Page<AssignmentSubmission> pageResult = submissionRepository.findAllByStudentId(studentId, pageable);
        List<AssignmentSubmissionResponse> content = pageResult.getContent().stream()
                .map(classroomMapper::toAssignmentSubmissionResponse)
                .collect(Collectors.toList());
        return PageResponse.of(pageResult, content);
    }
}
