package com.example.english_app.service.classroom;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.dto.request.classroom.AssignmentRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AssignmentResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionStatsResponse;
import com.example.english_app.dto.response.classroom.AssignmentSummaryResponse;
import com.example.english_app.dto.response.classroom.MySubmissionResponse;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.StudentAssignmentFilter;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.NotificationType;

import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.repository.classroom.AssignmentExtensionRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import com.example.english_app.service.notification.AnnouncementService;
import java.util.Objects;
import com.example.english_app.entity.enums.PlanName;
import java.util.Set;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentService {
    private final AssignmentRepository assignmentRepository;
    private final CourseRepository courseRepository;
    private final ClassroomMapper classroomMapper;
    private final CourseStudentRepository courseStudentRepository;
    private final PlanAccessService planAccessService;
    private final NotificationOutboxService notificationOutboxService;
    private final CourseAccessService courseAccessService;
    private final AssignmentSubmissionRepository submissionRepository;
    private final AssignmentReferenceService referenceService;
    private final VocabularyAssignmentService vocabularyAssignmentService;
    private final AnnouncementService announcementService;
    private final AssignmentExtensionRepository extensionRepository;

    @Transactional
    public AssignmentResponse createAssignment(Long teacherId, Long courseId, AssignmentRequest request) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());

        courseAccessService.requireCourseTeacher(teacherId, course);
        referenceService.validateTarget(request.getModuleType(), request.getRefId());
        User teacher = course.getTeacher();

        Assignment assignment = Assignment.builder()
                .title(request.getTitle())
                .course(course)
                .teacher(teacher)
                .description(request.getDescription())
                .moduleType(request.getModuleType())
                .refId(request.getRefId())
                .deadlineAt(request.getDeadlineAt())
                .contentUpdatedAt(LocalDateTime.now())
                .build();
        if (assignment.getModuleType() == ModuleType.VOCABULARY) {
            vocabularyAssignmentService.fixWords(assignment);
        }

        Assignment savedAssignment = assignmentRepository.save(assignment);

        List<CourseStudent> students = courseStudentRepository.findByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE);
        // Students whose plan no longer covers the course cannot open it, so they are not notified either.
        Set<Long> attending = planAccessService.canAttend(
                students.stream().map(cs -> cs.getStudent().getId()).toList(), course.getRequiredPlan());
        for (CourseStudent cs : students) {
            if (!attending.contains(cs.getStudent().getId())) continue;
             notificationOutboxService.enqueue(cs.getStudent().getId(), NotificationType.ASSIGNMENT,
                "Bài tập mới", 
                "Giáo viên vừa giao bài tập: " + savedAssignment.getTitle(), 
                "assignment-created:" + savedAssignment.getId() + ":" + cs.getStudent().getId(),
                NotificationOutboxService.target("ASSIGNMENT", "courseId", courseId, "assignmentId", savedAssignment.getId()));
        }

        return classroomMapper.toAssignmentResponse(savedAssignment);
    }

    public PageResponse<AssignmentResponse> getAssignmentsForTeacher(Long teacherId, Long courseId, String keyword,
            Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireCourseTeacher(teacherId, course);
        Page<Assignment> pageResult = assignmentRepository.findAllByCourseIdWithKeyword(courseId, keyword, pageable);
        long activeStudents = courseStudentRepository.countByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE);
        Map<Long, SubmissionCounts> counts = countSubmissions(pageResult.getContent());
        return toPageResponse(pageResult, assignment -> {
            AssignmentResponse response = classroomMapper.toAssignmentResponse(assignment);
            response.setSubmissionStats(buildStats(activeStudents,
                    counts.getOrDefault(assignment.getId(), SubmissionCounts.NONE)));
            return response;
        });
    }

    /** Counters of all the course's assignments for the page's KPI cards; they ignore the list's search. */
    public AssignmentSummaryResponse summaryForTeacher(Long teacherId, Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireCourseTeacher(teacherId, course);
        List<Assignment> assignments = assignmentRepository.findAllByCourseId(courseId);
        long activeStudents = courseStudentRepository.countByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE);
        LocalDateTime now = LocalDateTime.now();
        long submitted = 0;
        long pending = 0;
        for (SubmissionCounts submissionCounts : countSubmissions(assignments).values()) {
            AssignmentSubmissionStatsResponse stats = buildStats(activeStudents, submissionCounts);
            submitted += stats.getSubmittedCount();
            pending += stats.getSubmittedCount() - stats.getGradedCount();
        }
        return AssignmentSummaryResponse.builder()
                .total(assignments.size())
                .open(assignments.stream()
                        .filter(assignment -> assignment.getDeadlineAt() == null || assignment.getDeadlineAt().isAfter(now))
                        .count())
                .activeStudents(activeStudents)
                .pendingGrading(pending)
                .submitted(submitted)
                .expected(assignments.size() * activeStudents)
                .build();
    }

    public PageResponse<AssignmentResponse> getAssignmentsForStudent(Long studentId, Long courseId, String keyword,
            Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireActiveStudent(studentId, course);
        Page<Assignment> pageResult = assignmentRepository.findOpenByCourseIdWithKeyword(courseId, keyword, pageable);
        return toStudentPage(studentId, pageResult, false);
    }

    /** Teacher's view of one student of the course: every assignment of the course with the student's submission. */
    public PageResponse<AssignmentResponse> getAssignmentsOfStudent(Long actorId, Long courseId, Long studentId,
            Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, course);
        courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .orElseThrow(() -> ErrorCode.STUDENT_NOT_IN_COURSE.toException());
        Page<Assignment> pageResult = assignmentRepository.findAllByCourseIdWithKeyword(courseId, null, pageable);
        return toStudentPage(studentId, pageResult, false);
    }

    /** Assignments of every course the student is ACTIVE in, nearest deadline first, filtered by the student's progress. */
    public PageResponse<AssignmentResponse> getStudentAssignments(Long studentId, StudentAssignmentFilter filter,
            Pageable pageable) {
        List<PlanName> plans = planAccessService.attendablePlans(studentId);
        Page<Assignment> pageResult = switch (filter == null ? StudentAssignmentFilter.ALL : filter) {
            case ALL -> assignmentRepository.findAllForStudent(studentId, plans, pageable);
            case TODO -> assignmentRepository.findNotSubmittedForStudent(studentId, plans, pageable);
            case SUBMITTED -> assignmentRepository.findForStudentBySubmissionStatus(studentId, plans,
                    EnumSet.of(AssignmentSubmissionStatus.SUBMITTED, AssignmentSubmissionStatus.LATE), pageable);
            case GRADED -> assignmentRepository.findForStudentBySubmissionStatus(studentId, plans,
                    EnumSet.of(AssignmentSubmissionStatus.GRADED), pageable);
        };
        return toStudentPage(studentId, pageResult, true);
    }

    private PageResponse<AssignmentResponse> toStudentPage(Long studentId, Page<Assignment> pageResult,
            boolean withCourseName) {
        List<Long> ids = pageResult.getContent().stream().map(Assignment::getId).toList();
        Map<Long, AssignmentSubmission> mine = ids.isEmpty() ? Map.of()
                : submissionRepository.findAllByStudentIdAndAssignmentIdIn(studentId, ids).stream()
                        .collect(Collectors.toMap(submission -> submission.getAssignment().getId(), Function.identity()));
        Map<Long, AssignmentExtension> extensions = ids.isEmpty() ? Map.of()
                : extensionRepository.findByStudentIdAndAssignmentIdIn(studentId, ids).stream()
                        .collect(Collectors.toMap(ext -> ext.getAssignment().getId(), Function.identity(), (a, b) -> a));

        return toPageResponse(pageResult, assignment -> {
            AssignmentResponse response = classroomMapper.toAssignmentResponse(assignment);
            response.setMySubmission(toMySubmission(mine.get(assignment.getId())));
            AssignmentExtension ext = extensions.get(assignment.getId());
            if (ext != null) {
                response.setExtension(classroomMapper.toAssignmentExtensionResponse(ext));
                if (ext.getStatus() == AssignmentExtensionStatus.APPROVED) {
                    response.setEffectiveDeadlineAt(ext.getRequestedDeadline());
                } else {
                    response.setEffectiveDeadlineAt(assignment.getDeadlineAt());
                }
            } else {
                response.setEffectiveDeadlineAt(assignment.getDeadlineAt());
            }
            if (withCourseName) {
                response.setCourseName(assignment.getCourse().getName());
            }
            return response;
        });
    }

    private MySubmissionResponse toMySubmission(AssignmentSubmission submission) {
        if (submission == null) {
            return null;
        }
        boolean graded = submission.getStatus() == AssignmentSubmissionStatus.GRADED;
        return MySubmissionResponse.builder()
                .id(submission.getId())
                .status(submission.getStatus())
                .score(graded ? submission.getScore() : null)
                .submittedAt(submission.getSubmittedAt())
                .commentedAt(submission.getCommentedAt())
                .hasTeacherComment(graded && (submission.getTeacherCommentText() != null
                        || submission.getTeacherAudioCommentUrl() != null))
                .build();
    }

    /**
     * Assignments of several courses with their submission stats, counted in one query; {@code activeStudents} holds
     * the active enrollments of each course id (a course missing from it has none).
     */
    public List<AssignmentResponse> withSubmissionStats(List<Assignment> assignments, Map<Long, Long> activeStudents) {
        Map<Long, SubmissionCounts> counts = countSubmissions(assignments);
        return assignments.stream().map(assignment -> {
            AssignmentResponse response = classroomMapper.toAssignmentResponse(assignment);
            response.setSubmissionStats(buildStats(activeStudents.getOrDefault(assignment.getCourse().getId(), 0L),
                    counts.getOrDefault(assignment.getId(), SubmissionCounts.NONE)));
            return response;
        }).toList();
    }

    /** Submissions of one assignment by status, and how many came in after the deadline. */
    private record SubmissionCounts(Map<AssignmentSubmissionStatus, Long> byStatus, long late) {
        static final SubmissionCounts NONE = new SubmissionCounts(Map.of(), 0);
    }

    private Map<Long, SubmissionCounts> countSubmissions(List<Assignment> assignments) {
        if (assignments.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = assignments.stream().map(Assignment::getId).toList();
        Map<Long, Map<AssignmentSubmissionStatus, Long>> byStatus = new HashMap<>();
        Map<Long, Long> late = new HashMap<>();
        for (AssignmentSubmissionRepository.SubmissionStatusCount row
                : submissionRepository.countByAssignmentIdsAndStatus(ids, ClassStudentStatus.ACTIVE)) {
            byStatus.computeIfAbsent(row.getAssignmentId(), id -> new EnumMap<>(AssignmentSubmissionStatus.class))
                    .put(row.getStatus(), row.getTotal());
            late.merge(row.getAssignmentId(), row.getLate() != null ? row.getLate() : 0L, Long::sum);
        }
        Map<Long, SubmissionCounts> counts = new HashMap<>();
        byStatus.forEach((id, statuses) -> counts.put(id, new SubmissionCounts(statuses, late.getOrDefault(id, 0L))));
        return counts;
    }

    private AssignmentSubmissionStatsResponse buildStats(long activeStudents, SubmissionCounts counts) {
        long submitted = counts.byStatus().getOrDefault(AssignmentSubmissionStatus.SUBMITTED, 0L);
        long lateUngraded = counts.byStatus().getOrDefault(AssignmentSubmissionStatus.LATE, 0L);
        long graded = counts.byStatus().getOrDefault(AssignmentSubmissionStatus.GRADED, 0L);
        return AssignmentSubmissionStatsResponse.builder()
                .activeStudents(activeStudents)
                .submittedCount(submitted + lateUngraded + graded)
                .lateCount(counts.late())
                .gradedCount(graded)
                .notSubmittedCount(Math.max(0L, activeStudents - submitted - lateUngraded - graded))
                .build();
    }

    private PageResponse<AssignmentResponse> toPageResponse(Page<Assignment> pageResult,
            Function<Assignment, AssignmentResponse> mapper) {
        List<AssignmentResponse> content = pageResult.getContent().stream()
                .map(mapper)
                .collect(Collectors.toList());
        return PageResponse.of(pageResult, content);
    }

    @Transactional
    public AssignmentResponse updateAssignment(Long teacherId, Long courseId, Long assignmentId, AssignmentRequest request) {
        Assignment assignment = assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());
        referenceService.validateTarget(request.getModuleType(), request.getRefId());
        boolean contentChanged = assignment.getModuleType() != request.getModuleType()
                || !assignment.getRefId().equals(request.getRefId());
        if (contentChanged && submissionRepository.existsByAssignmentId(assignmentId)) {
            throw ErrorCode.ASSIGNMENT_HAS_SUBMISSIONS.toException();
        }
        boolean deadlineChanged = !Objects.equals(assignment.getDeadlineAt(), request.getDeadlineAt());
        assignment.setTitle(request.getTitle());
        assignment.setDescription(request.getDescription());
        assignment.setModuleType(request.getModuleType());
        assignment.setRefId(request.getRefId());
        assignment.setDeadlineAt(request.getDeadlineAt());
        if (contentChanged) {
            // A new topic is a new assignment: rounds before now no longer count, the word list is fixed again.
            assignment.setContentUpdatedAt(LocalDateTime.now());
            assignment.setVocabularyIds(null);
            if (assignment.getModuleType() == ModuleType.VOCABULARY) {
                vocabularyAssignmentService.fixWords(assignment);
            }
        }
        Assignment saved = assignmentRepository.save(assignment);
        if (deadlineChanged) {
            // Extended: submissions now on time are no longer LATE; shortened: those after it become LATE.
            submissionRepository.recomputeLateness(assignment.getId(), assignment.getDeadlineAt());
        }
        if (deadlineChanged || contentChanged) {
            // Only what a student acts on; a reworded title or description is not worth a notification.
            String body = contentChanged
                    ? "Giáo viên đã đổi nội dung bài tập \"" + assignment.getTitle() + "\"."
                    : assignment.getDeadlineAt() == null
                            ? "Bài tập \"" + assignment.getTitle() + "\" không còn giới hạn hạn nộp."
                            : "Hạn nộp bài tập \"" + assignment.getTitle() + "\" đổi thành "
                                    + assignment.getDeadlineAt().format(DEADLINE) + ".";
            announcementService.notifyPendingStudents(assignment, NotificationType.ASSIGNMENT, "Bài tập đã thay đổi", body,
                    "assignment-updated:" + assignment.getId() + ":" + assignment.getDeadlineAt() + ":"
                            + assignment.getContentUpdatedAt(),
                    NotificationOutboxService.target("ASSIGNMENT", "courseId", courseId, "assignmentId", assignment.getId()));
        }
        return classroomMapper.toAssignmentResponse(saved);
    }

    private static final DateTimeFormatter DEADLINE =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    @Transactional
    public void deleteAssignment(Long teacherId, Long courseId, Long assignmentId) {
        Assignment assignment = assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        if (!assignment.getCourse().getId().equals(courseId)) {
            throw ErrorCode.ASSIGNMENT_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseTeacher(teacherId, assignment.getCourse());
        if (submissionRepository.existsByAssignmentId(assignmentId)) {
            throw ErrorCode.ASSIGNMENT_HAS_SUBMISSIONS.toException();
        }
        assignmentRepository.delete(assignment);
    }
}
