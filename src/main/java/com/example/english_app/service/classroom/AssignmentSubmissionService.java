package com.example.english_app.service.classroom;

import com.example.english_app.service.adaptive.event.LearningActivityEvents;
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

    @Transactional
    public AssignmentSubmissionResponse submitAssignment(Long studentId, Long courseId, Long assignmentId,
            AssignmentSubmissionRequest request) {
        Assignment assignment = assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        courseAccessService.requireActiveStudent(student.getId(), assignment.getCourse());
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
        if (wordList) {
            submission.setResultSnapshot(vocabularyAssignmentService.snapshot(assignment, studentId, submittedAt));
            submission.setResultRefId(null);
        } else {
            submission.setResultRefId(resultRefId);
        }
        submission.setStatus(assignment.getDeadlineAt() != null && submittedAt.isAfter(assignment.getDeadlineAt())
                ? AssignmentSubmissionStatus.LATE
                : AssignmentSubmissionStatus.SUBMITTED);
        submission.setSubmittedAt(submittedAt);

        AssignmentSubmission saved = submissionRepository.save(submission);
        // Read before auto-grading replaces LATE with GRADED.
        boolean late = saved.getStatus() == AssignmentSubmissionStatus.LATE;
        if (assignment.getModuleType().isSkillExercise()) {
            saved = gradeSkillExercise(saved, resultRefId);
        }
        if (assignment.getTeacher() != null) {
            notificationOutboxService.enqueue(assignment.getTeacher().getId(), NotificationType.ASSIGNMENT,
                    late ? "Bài nộp trễ" : "Bài nộp mới",
                    student.getFullName() + " đã nộp bài \"" + assignment.getTitle() + "\"" + (late ? " (sau hạn nộp)." : "."),
                    "submission-received:" + saved.getId() + ":" + submittedAt,
                    submissionTarget(assignment, saved));
        }
        return classroomMapper.toAssignmentSubmissionResponse(saved);
    }

    /** The notification target of one submission: the web opens it on the grading page. */
    static ObjectNode submissionTarget(Assignment assignment, AssignmentSubmission submission) {
        return NotificationOutboxService.target("SUBMISSION", "courseId", assignment.getCourse().getId(),
                "assignmentId", assignment.getId(), "submissionId", submission.getId());
    }

    /**
     * Reading, listening and grammar answers are graded by the server, so the submission is GRADED at once with the
     * attempt's score; the teacher can still add comments or change the score. Like a teacher's grading, it is a
     * learning event, and it blocks resubmitting.
     */
    private AssignmentSubmission gradeSkillExercise(AssignmentSubmission submission, Long attemptId) {
        Short score = skillExerciseAttemptRepository.findById(attemptId)
                .map(attempt -> attempt.getScore())
                .orElseThrow(() -> ErrorCode.INVALID_REQUEST.toException());
        submission.setScore(BigDecimal.valueOf(score));
        submission.setStatus(AssignmentSubmissionStatus.GRADED);
        submission.setGradingRevision(submission.getGradingRevision() + 1);
        AssignmentSubmission graded = submissionRepository.save(submission);
        learningActivityEvents.assignmentGraded(graded);
        return graded;
    }

    @Transactional
    public AssignmentSubmissionResponse gradeSubmission(Long teacherId, Long courseId, Long assignmentId,
            Long submissionId, GradeSubmissionRequest request) {
        assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        AssignmentSubmission submission = submissionRepository.findByIdForUpdate(submissionId)
                .orElseThrow(() -> ErrorCode.SUBMISSION_NOT_FOUND.toException());
        if (!submission.getAssignment().getId().equals(assignmentId)
                || !submission.getAssignment().getCourse().getId().equals(courseId)) {
            throw ErrorCode.SUBMISSION_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, submission.getAssignment().getCourse());
        if (request.getStatus() != AssignmentSubmissionStatus.GRADED || request.getScore() == null
                || request.getScore().signum() < 0 || request.getScore().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        // Saving a grade again without changing it is not a new grading: no revision, event or notification.
        if (submission.getStatus() == AssignmentSubmissionStatus.GRADED && unchanged(submission, request)) {
            return classroomMapper.toAssignmentSubmissionResponse(submission);
        }

        submission.setScore(request.getScore());
        submission.setGradingRevision(submission.getGradingRevision() + 1);
        submission.setTeacherCommentText(request.getTeacherCommentText());
        submission.setTeacherAudioCommentUrl(request.getTeacherAudioCommentUrl());
        submission.setStatus(request.getStatus());
        submission.setCommentedAt(LocalDateTime.now());

        AssignmentSubmission savedSubmission = submissionRepository.save(submission);
        learningActivityEvents.assignmentGraded(savedSubmission);

        notificationOutboxService.enqueue(savedSubmission.getStudent().getId(), NotificationType.GRADE,
            "Đã có điểm", 
            "Bài tập " + savedSubmission.getAssignment().getTitle() + " đã được chấm điểm.", 
            "submission-graded:" + savedSubmission.getId() + ":" + savedSubmission.getGradingRevision());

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
        Page<AssignmentSubmission> pageResult = status == null
                ? submissionRepository.findAllByAssignmentId(assignmentId, pageable)
                : submissionRepository.findAllByAssignmentIdAndStatus(assignmentId, status, pageable);
        List<AssignmentSubmissionResponse> content = pageResult.getContent().stream()
                .map(classroomMapper::toAssignmentSubmissionResponse)
                .collect(Collectors.toList());
        return PageResponse.<AssignmentSubmissionResponse>builder()
                .content(content)
                .currentPage(pageResult.getNumber() + 1)
                .pageSize(pageResult.getSize())
                .totalElements(pageResult.getTotalElements())
                .totalPages(pageResult.getTotalPages())
                .build();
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
        courseAccessService.requireActiveStudent(studentId, assignment.getCourse());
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
        return PageResponse.<AssignmentSubmissionResponse>builder()
                .content(content)
                .currentPage(pageResult.getNumber() + 1)
                .pageSize(pageResult.getSize())
                .totalElements(pageResult.getTotalElements())
                .totalPages(pageResult.getTotalPages())
                .build();
    }
}
