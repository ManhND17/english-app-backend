package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.LearningLogEntryResponse;
import com.example.english_app.entity.adaptive.LearnerMilestone;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The learning log of a teacher's classes, newest first: every study activity of their active students (flashcards,
 * mini-game rounds, pronunciation, AI speaking, skill exercises, placement and final tests), their submitted and
 * graded assignments and the milestones they reached, filtered by course, student, kind and day range.
 * Admins see every course.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherLearningLogService {

    /** What a student does themselves; roadmap steps are already in the milestones. */
    static final Set<LearningEventType> STUDY_TYPES = EnumSet.of(
            LearningEventType.VOCAB_REVIEWED,
            LearningEventType.VOCAB_ROUND_COMPLETED,
            LearningEventType.PRONUNCIATION_PRACTICED,
            LearningEventType.SPEAKING_SESSION_EVALUATED,
            LearningEventType.SKILL_EXERCISE_COMPLETED,
            LearningEventType.PLACEMENT_COMPLETED,
            LearningEventType.FINAL_TEST_COMPLETED,
            LearningEventType.ASSIGNMENT_GRADED);
    static final String SUBMITTED = "ASSIGNMENT_SUBMITTED";
    static final String MILESTONE = "MILESTONE";
    static final int DEFAULT_DAYS = 7;
    static final int MAX_RANGE_DAYS = 366;
    static final int MAX_PAGE_SIZE = 100;
    private static final TypeReference<Map<String, Object>> PAYLOAD = new TypeReference<>() {
    };

    private final CourseAccessService courseAccessService;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final LearningEventRepository learningEventRepository;
    private final LearnerMilestoneRepository milestoneRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final AssignmentRepository assignmentRepository;
    private final StudentActivityService activityService;
    private final ObjectMapper objectMapper;

    public PageResponse<LearningLogEntryResponse> log(Long actorId, Long courseId, Long studentId, String type,
            LocalDate from, LocalDate to, int page, int size) {
        return log(actorId, courseId, studentId, type, from, to, page, size, LocalDate.now());
    }

    /**
     * {@code type} is a study LearningEventType name, ASSIGNMENT_SUBMITTED or MILESTONE; empty means all of them.
     * A course or student outside the actor's classes, or an unknown kind, gives an empty page rather than an error,
     * so ids cannot be probed. Days default to the last week, are put in order, end today at the latest and span a
     * year at most. The three sources are merged newest first: each gives its newest rows up to the end of the page.
     */
    PageResponse<LearningLogEntryResponse> log(Long actorId, Long courseId, Long studentId, String type,
            LocalDate from, LocalDate to, int page, int size, LocalDate today) {
        int pageSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int pageIndex = Math.max(0, page);
        PageRequest pageable = PageRequest.of(pageIndex, pageSize);
        LocalDate end = to == null || to.isAfter(today) ? today : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_DAYS - 1L) : from;
        if (start.isAfter(end)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_RANGE_DAYS) {
            start = end.minusDays(MAX_RANGE_DAYS - 1L);
        }
        LocalDateTime fromTime = start.atStartOfDay();
        LocalDateTime toTime = end.plusDays(1).atStartOfDay();

        List<Course> courses = (courseAccessService.seesEveryCourse(actorId)
                ? courseRepository.findAll()
                : courseRepository.findByTeacherIdOrderByIdAsc(actorId)).stream()
                .filter(course -> courseId == null || course.getId().equals(courseId))
                .toList();
        List<Long> courseIds = courses.stream().map(Course::getId).toList();
        // Each student once, with the first of the actor's courses they are in.
        Map<Long, CourseStudent> enrollments = new LinkedHashMap<>();
        if (!courseIds.isEmpty()) {
            courseStudentRepository.findActiveInCourses(courseIds)
                    .forEach(cs -> enrollments.putIfAbsent(cs.getStudent().getId(), cs));
        }
        Set<Long> students = studentId == null ? enrollments.keySet()
                : enrollments.containsKey(studentId) ? Set.of(studentId) : Set.of();

        boolean all = type == null || type.isBlank();
        Set<LearningEventType> eventTypes = all ? STUDY_TYPES : eventType(type).map(Set::of).orElse(Set.of());
        boolean withSubmissions = all || SUBMITTED.equals(type);
        boolean withMilestones = all || MILESTONE.equals(type);
        if (students.isEmpty() || (eventTypes.isEmpty() && !withSubmissions && !withMilestones)) {
            return PageResponse.of(new PageImpl<>(List.<LearningLogEntryResponse>of(), pageable, 0));
        }

        PageRequest head = PageRequest.of(0, (pageIndex + 1) * pageSize);
        List<LearningLogEntryResponse> merged = new ArrayList<>();
        long total = 0;
        if (!eventTypes.isEmpty()) {
            Page<LearningEvent> events = learningEventRepository.findLog(students, eventTypes, fromTime, toTime, head);
            total += events.getTotalElements();
            merged.addAll(fromEvents(events.getContent(), enrollments));
        }
        if (withSubmissions) {
            Page<AssignmentSubmission> submissions = submissionRepository.findLog(students, courseIds, fromTime, toTime, head);
            total += submissions.getTotalElements();
            submissions.getContent().forEach(submission -> merged.add(fromSubmission(submission, enrollments)));
        }
        if (withMilestones) {
            Page<LearnerMilestone> milestones = milestoneRepository
                    .findByStudentIdInAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
                            students, fromTime, toTime, head);
            total += milestones.getTotalElements();
            milestones.getContent().forEach(milestone -> merged.add(fromMilestone(milestone, enrollments)));
        }
        List<LearningLogEntryResponse> window = merged.stream()
                .sorted(Comparator.comparing(LearningLogEntryResponse::occurredAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .skip((long) pageIndex * pageSize)
                .limit(pageSize)
                .toList();
        return PageResponse.of(new PageImpl<>(window, pageable, total));
    }

    private static java.util.Optional<LearningEventType> eventType(String type) {
        try {
            LearningEventType parsed = LearningEventType.valueOf(type);
            return STUDY_TYPES.contains(parsed) ? java.util.Optional.of(parsed) : java.util.Optional.empty();
        } catch (IllegalArgumentException exception) {
            return java.util.Optional.empty();
        }
    }

    private List<LearningLogEntryResponse> fromEvents(List<LearningEvent> events, Map<Long, CourseStudent> enrollments) {
        StudentActivityService.Titles titles = activityService.titles(events);
        Map<Long, String> assignments = assignmentRepository.findAllById(events.stream()
                        .filter(event -> event.getEventType() == LearningEventType.ASSIGNMENT_GRADED && event.getEntityId() != null)
                        .map(LearningEvent::getEntityId).distinct().toList()).stream()
                .collect(Collectors.toMap(Assignment::getId, Assignment::getTitle));
        return events.stream().map(event -> {
            String title = event.getEventType() == LearningEventType.ASSIGNMENT_GRADED
                    ? assignments.get(event.getEntityId()) : titles.of(event);
            return entry(event.getOccurredAt(), event.getEventType().name(), event.getSkill(), title, event.getScore(),
                    event.getDurationSeconds(), enrollments.get(event.getStudentId()), null, null);
        }).toList();
    }

    private LearningLogEntryResponse fromSubmission(AssignmentSubmission submission, Map<Long, CourseStudent> enrollments) {
        Assignment assignment = submission.getAssignment();
        LearnerSkill skill = assignment.getModuleType() == null ? null : LearnerSkill.valueOf(assignment.getModuleType().name());
        Short score = submission.getStatus() == AssignmentSubmissionStatus.GRADED && submission.getScore() != null
                ? (short) Math.round(submission.getScore().doubleValue()) : null;
        CourseStudent enrollment = enrollments.get(submission.getStudent().getId());
        LearningLogEntryResponse base = entry(submission.getSubmittedAt(), SUBMITTED, skill, assignment.getTitle(), score,
                null, enrollment, null, null);
        // A submission belongs to its own course, which may not be the student's first course of the teacher.
        return new LearningLogEntryResponse(base.occurredAt(), base.type(), base.skill(), base.title(), base.score(),
                base.durationSeconds(), base.studentId(), base.studentName(), base.avatarUrl(),
                assignment.getCourse().getId(), assignment.getCourse().getName(), null, null);
    }

    private LearningLogEntryResponse fromMilestone(LearnerMilestone milestone, Map<Long, CourseStudent> enrollments) {
        Map<String, Object> payload;
        try {
            payload = milestone.getPayload() == null ? Map.of() : objectMapper.readValue(milestone.getPayload(), PAYLOAD);
        } catch (Exception exception) {
            payload = Map.of();
        }
        return entry(milestone.getAchievedAt(), MILESTONE, null, null, null, null,
                enrollments.get(milestone.getStudentId()), milestone.getMilestoneType().name(), payload);
    }

    private static LearningLogEntryResponse entry(LocalDateTime at, String type, LearnerSkill skill, String title,
            Short score, Integer duration, CourseStudent enrollment, String subtype, Map<String, Object> payload) {
        return new LearningLogEntryResponse(at, type, skill, title, score, duration,
                enrollment.getStudent().getId(), enrollment.getStudent().getFullName(), enrollment.getStudent().getAvatarUrl(),
                enrollment.getCourse().getId(), enrollment.getCourse().getName(), subtype, payload);
    }
}
