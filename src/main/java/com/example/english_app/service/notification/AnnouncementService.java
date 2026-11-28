package com.example.english_app.service.notification;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.dto.request.AnnouncementRequest;
import com.example.english_app.dto.response.AnnouncementResponse;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.notification.Announcement;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.notification.AnnouncementRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.course.CourseAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import com.example.english_app.service.subscription.PlanAccessService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/**
 * Messages a teacher or an admin sends by hand: free announcements and reminders to submit an assignment. Every
 * recipient gets an ordinary notification (bell + push) through the outbox; the announcement row keeps the history.
 */
@Service
@RequiredArgsConstructor
public class AnnouncementService {

    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    /** A student gets at most one reminder per assignment per clock hour, however often the teacher clicks. */
    private static final DateTimeFormatter REMINDER_WINDOW = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final AnnouncementRepository announcementRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final CourseAccessService courseAccessService;
    private final NotificationOutboxService notificationOutboxService;
    private final PlanAccessService planAccessService;

    /** Admins see everything that was sent; a teacher sees what they sent. */
    @Transactional(readOnly = true)
    public PageResponse<AnnouncementResponse> list(Long actorId, Announcement.Kind kind, Pageable pageable) {
        User actor = requireUser(actorId);
        Long senderId = actor.getRole() == Role.ADMIN ? null : actorId;
        return PageResponse.of(announcementRepository.search(senderId, kind, pageable).map(this::toResponse));
    }

    /** Teachers announce to a course they teach; admins also to every student, every teacher or everyone. */
    @Transactional
    @AdminAudited(action = AdminAuditAction.ANNOUNCEMENT_SENT, targetId = "#result.id()", targetLabel = "#result.title()", detail = "#result.audience() + ' · ' + #result.recipientCount() + ' người nhận'")
    public AnnouncementResponse send(Long actorId, AnnouncementRequest request) {
        User sender = requireUser(actorId);
        Course course = null;
        Set<Long> recipients = new LinkedHashSet<>();
        switch (request.audience()) {
            case COURSE -> {
                if (request.courseId() == null) {
                    throw ErrorCode.INVALID_REQUEST.toException();
                }
                course = courseRepository.findById(request.courseId())
                        .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
                courseAccessService.requireTeacherOrAdmin(actorId, course);
                activeStudents(course.getId()).forEach(student -> recipients.add(student.getId()));
            }
            case ALL_STUDENTS, ALL_TEACHERS, ALL_USERS -> {
                if (sender.getRole() != Role.ADMIN) {
                    throw ErrorCode.ANNOUNCEMENT_AUDIENCE_NOT_ALLOWED.toException();
                }
                for (Role role : rolesOf(request.audience())) {
                    recipients.addAll(userRepository.findActiveIdsByRole(role));
                }
            }
            case SELECTED_USERS -> {
                if (sender.getRole() != Role.ADMIN) {
                    throw ErrorCode.ANNOUNCEMENT_AUDIENCE_NOT_ALLOWED.toException();
                }
                if (request.userIds() == null || request.userIds().isEmpty()) {
                    throw ErrorCode.INVALID_REQUEST.toException();
                }
                // Locked or deleted accounts are skipped; if none is left the send fails as having no recipients.
                recipients.addAll(userRepository.findActiveIdsByIdIn(Set.copyOf(request.userIds())));
            }
            default -> throw ErrorCode.ANNOUNCEMENT_AUDIENCE_NOT_ALLOWED.toException();
        }
        recipients.remove(actorId);
        if (recipients.isEmpty()) {
            throw ErrorCode.ANNOUNCEMENT_NO_RECIPIENTS.toException();
        }

        String title = request.title().trim();
        String body = request.body().trim();
        Announcement saved = announcementRepository.save(Announcement.builder()
                .sender(sender)
                .kind(Announcement.Kind.ANNOUNCEMENT)
                .audience(request.audience())
                .course(course)
                .title(title)
                .body(body)
                .recipientCount(recipients.size())
                .build());
        // A course announcement opens the course; a system-wide one has nowhere specific to go.
        JsonNode target = course != null ? NotificationOutboxService.target("COURSE", "courseId", course.getId()) : null;
        recipients.forEach(recipientId -> notificationOutboxService.enqueue(recipientId, NotificationType.ANNOUNCEMENT,
                title, body, "announcement:" + saved.getId() + ":" + recipientId, target));
        return toResponse(saved);
    }

    /** The course's assignments, newest deadline first, each with how many students still have to submit it. */
    @Transactional(readOnly = true)
    public List<AnnouncementResponse.ReminderAssignment> courseAssignments(Long actorId, Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, course);
        List<User> students = activeStudents(courseId);
        List<Assignment> assignments = assignmentRepository.findAllByCourseId(courseId);
        // Every submission of the course's assignments in one query, not one query per assignment.
        Map<Long, Set<Long>> submitted = assignments.isEmpty() ? Map.of()
                : submissionRepository.findSubmitters(assignments.stream().map(Assignment::getId).toList()).stream()
                        .collect(Collectors.groupingBy(AssignmentSubmissionRepository.Submitter::assignmentId,
                                Collectors.mapping(AssignmentSubmissionRepository.Submitter::studentId, Collectors.toSet())));
        return assignments.stream()
                .sorted(Comparator.comparing(Assignment::getDeadlineAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Assignment::getId, Comparator.reverseOrder()))
                .map(assignment -> new AnnouncementResponse.ReminderAssignment(assignment.getId(), assignment.getTitle(),
                        assignment.getModuleType(), assignment.getDeadlineAt(),
                        notIn(students, submitted.getOrDefault(assignment.getId(), Set.of())).size()))
                .toList();
    }

    /** The course's ACTIVE students who have not submitted the assignment, by name. */
    @Transactional(readOnly = true)
    public List<AnnouncementResponse.PendingStudent> pendingStudents(Long actorId, Long assignmentId) {
        Assignment assignment = requireAssignment(actorId, assignmentId);
        return pending(assignment).stream()
                .map(student -> new AnnouncementResponse.PendingStudent(
                        student.getId(), student.getFullName(), student.getEmail(), student.getAvatarUrl()))
                .toList();
    }

    @Transactional
    public AnnouncementResponse.ReminderResult remind(Long actorId, AnnouncementRequest.Reminder request) {
        Assignment assignment = requireAssignment(actorId, request.assignmentId());
        boolean selected = request.studentIds() != null && !request.studentIds().isEmpty();
        Set<Long> wanted = selected ? Set.copyOf(request.studentIds()) : Set.of();
        List<User> targets = pending(assignment).stream()
                .filter(student -> !selected || wanted.contains(student.getId()))
                .toList();
        if (targets.isEmpty()) {
            throw ErrorCode.ANNOUNCEMENT_NO_RECIPIENTS.toException();
        }

        String window = LocalDateTime.now(AppTimeZone.ZONE).format(REMINDER_WINDOW);
        String title = "Nhắc nộp bài: " + assignment.getTitle();
        if (title.length() > 300) title = title.substring(0, 300);
        String body = reminderBody(assignment, request.message());
        List<Long> reminded = new ArrayList<>();
        int skipped = 0;
        for (User student : targets) {
            String key = "assignment-reminder:" + assignment.getId() + ":" + student.getId() + ":" + window;
            if (notificationOutboxService.enqueue(student.getId(), NotificationType.ASSIGNMENT_DUE, title, body, key,
                    NotificationOutboxService.assignmentTarget(assignment))) {
                reminded.add(student.getId());
            } else {
                skipped++;
            }
        }
        if (reminded.isEmpty()) {
            return new AnnouncementResponse.ReminderResult(0, skipped, null);
        }

        Announcement saved = announcementRepository.save(Announcement.builder()
                .sender(requireUser(actorId))
                .kind(Announcement.Kind.ASSIGNMENT_REMINDER)
                .audience(selected ? Announcement.Audience.SELECTED_STUDENTS : Announcement.Audience.COURSE)
                .course(assignment.getCourse())
                .assignment(assignment)
                .title(title)
                .body(body)
                .recipientCount(reminded.size())
                .build());
        return new AnnouncementResponse.ReminderResult(reminded.size(), skipped, toResponse(saved));
    }

    /**
     * Notifies the course's ACTIVE students whose plan covers it (the others cannot open it). The key is
     * {@code keyPrefix + ":" + studentId}.
     */
    @Transactional
    public void notifyCourseStudents(Course course, NotificationType type, String title, String body, String keyPrefix,
                                     JsonNode target) {
        List<User> students = activeStudents(course.getId());
        Set<Long> attending = planAccessService.canAttend(students.stream().map(User::getId).toList(),
                course.getRequiredPlan());
        students.stream()
                .filter(student -> attending.contains(student.getId()))
                .forEach(student -> notificationOutboxService.enqueue(student.getId(), type, title, body,
                        keyPrefix + ":" + student.getId(), target));
    }

    /** Same, for the students who have not submitted the assignment yet. */
    @Transactional
    public void notifyPendingStudents(Assignment assignment, NotificationType type, String title, String body,
                                      String keyPrefix, JsonNode target) {
        List<User> pending = pending(assignment);
        Set<Long> attending = planAccessService.canAttend(pending.stream().map(User::getId).toList(),
                assignment.getCourse().getRequiredPlan());
        pending.stream()
                .filter(student -> attending.contains(student.getId()))
                .forEach(student -> notificationOutboxService.enqueue(student.getId(), type, title, body,
                        keyPrefix + ":" + student.getId(), target));
    }

    private static String reminderBody(Assignment assignment, String message) {
        LocalDateTime deadline = assignment.getDeadlineAt();
        StringBuilder body = new StringBuilder("Bạn chưa nộp bài tập \"").append(assignment.getTitle()).append("\"");
        if (deadline == null) {
            body.append(". Hãy hoàn thành và nộp bài nhé.");
        } else if (deadline.isBefore(LocalDateTime.now(AppTimeZone.ZONE))) {
            body.append(", đã quá hạn lúc ").append(deadline.format(DEADLINE))
                    .append(". Bạn vẫn có thể nộp (bài sẽ được ghi là nộp trễ).");
        } else {
            body.append(", hạn nộp lúc ").append(deadline.format(DEADLINE)).append(". Hãy hoàn thành và nộp bài nhé.");
        }
        if (message != null && !message.isBlank()) {
            body.append("\nLời nhắn: ").append(message.trim());
        }
        return body.toString();
    }

    private Assignment requireAssignment(Long actorId, Long assignmentId) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> ErrorCode.ASSIGNMENT_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, assignment.getCourse());
        return assignment;
    }

    private List<User> pending(Assignment assignment) {
        Set<Long> submitted = submissionRepository.findSubmitters(List.of(assignment.getId())).stream()
                .map(AssignmentSubmissionRepository.Submitter::studentId)
                .collect(Collectors.toSet());
        return notIn(activeStudents(assignment.getCourse().getId()), submitted);
    }

    private static List<User> notIn(List<User> students, Set<Long> submitted) {
        return students.stream()
                .filter(student -> !submitted.contains(student.getId()))
                .toList();
    }

    /** ACTIVE enrollments whose account can still sign in. */
    private List<User> activeStudents(Long courseId) {
        return courseStudentRepository.findWithStudentByCourseIdAndStatus(courseId, CourseStudentStatus.ACTIVE).stream()
                .map(enrollment -> enrollment.getStudent())
                .filter(student -> Boolean.TRUE.equals(student.getIsActive()) && student.getDeletedAt() == null)
                .toList();
    }

    private static List<Role> rolesOf(Announcement.Audience audience) {
        return switch (audience) {
            case ALL_STUDENTS -> List.of(Role.STUDENT);
            case ALL_TEACHERS -> List.of(Role.TEACHER);
            default -> List.of(Role.STUDENT, Role.TEACHER, Role.ADMIN);
        };
    }

    private User requireUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    private AnnouncementResponse toResponse(Announcement announcement) {
        Course course = announcement.getCourse();
        Assignment assignment = announcement.getAssignment();
        User sender = announcement.getSender();
        return new AnnouncementResponse(
                announcement.getId(),
                announcement.getKind(),
                announcement.getAudience(),
                course == null ? null : course.getId(),
                course == null ? null : course.getName(),
                assignment == null ? null : assignment.getId(),
                assignment == null ? null : assignment.getTitle(),
                announcement.getTitle(),
                announcement.getBody(),
                announcement.getRecipientCount(),
                sender.getId(),
                sender.getFullName(),
                announcement.getCreatedAt());
    }
}
