package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.LearningLogEntryResponse;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The learning log of a teacher's classes: every study activity of their active students (flashcards, mini-game
 * rounds, pronunciation, AI speaking, skill exercises, placement and final tests), newest first, filtered by course,
 * student, kind and day range. Admins see every course.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherLearningLogService {

    /** What a student does themselves; roadmap steps and gradings are shown elsewhere. */
    static final Set<LearningEventType> STUDY_TYPES = EnumSet.of(
            LearningEventType.VOCAB_REVIEWED,
            LearningEventType.VOCAB_ROUND_COMPLETED,
            LearningEventType.PRONUNCIATION_PRACTICED,
            LearningEventType.SPEAKING_SESSION_EVALUATED,
            LearningEventType.SKILL_EXERCISE_COMPLETED,
            LearningEventType.PLACEMENT_COMPLETED,
            LearningEventType.FINAL_TEST_COMPLETED);
    static final int DEFAULT_DAYS = 7;
    static final int MAX_RANGE_DAYS = 366;
    static final int MAX_PAGE_SIZE = 100;

    private final CourseAccessService courseAccessService;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final LearningEventRepository learningEventRepository;
    private final StudentActivityService activityService;

    public PageResponse<LearningLogEntryResponse> log(Long actorId, Long courseId, Long studentId, LearningEventType type,
            LocalDate from, LocalDate to, int page, int size) {
        return log(actorId, courseId, studentId, type, from, to, page, size, LocalDate.now());
    }

    /**
     * A course or student outside the actor's classes, or a kind that is not a study activity, gives an empty page
     * rather than an error, so ids cannot be probed. Days default to the last week, are put in order, end today at
     * the latest and span a year at most.
     */
    PageResponse<LearningLogEntryResponse> log(Long actorId, Long courseId, Long studentId, LearningEventType type,
            LocalDate from, LocalDate to, int page, int size, LocalDate today) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE_SIZE)));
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

        List<Long> courseIds = (courseAccessService.seesEveryCourse(actorId)
                ? courseRepository.findAll()
                : courseRepository.findByTeacherIdOrderByIdAsc(actorId)).stream()
                .map(Course::getId)
                .filter(id -> courseId == null || id.equals(courseId))
                .toList();
        // Each student once, with the first of the actor's courses they are in.
        Map<Long, CourseStudent> enrollments = new LinkedHashMap<>();
        if (!courseIds.isEmpty()) {
            courseStudentRepository.findActiveInCourses(courseIds)
                    .forEach(cs -> enrollments.putIfAbsent(cs.getStudent().getId(), cs));
        }
        Set<Long> students = studentId == null ? enrollments.keySet()
                : enrollments.containsKey(studentId) ? Set.of(studentId) : Set.of();
        Set<LearningEventType> types = type == null ? STUDY_TYPES
                : STUDY_TYPES.contains(type) ? Set.of(type) : Set.of();
        if (students.isEmpty() || types.isEmpty()) {
            return PageResponse.of(new PageImpl<>(List.<LearningLogEntryResponse>of(), pageable, 0));
        }

        Page<LearningEvent> events = learningEventRepository.findLog(students, types,
                start.atStartOfDay(), end.plusDays(1).atStartOfDay(), pageable);
        StudentActivityService.Titles titles = activityService.titles(events.getContent());
        List<LearningLogEntryResponse> entries = events.getContent().stream().map(event -> {
            CourseStudent enrollment = enrollments.get(event.getStudentId());
            return new LearningLogEntryResponse(event.getOccurredAt(), event.getEventType().name(), event.getSkill(),
                    titles.of(event), event.getScore(), event.getDurationSeconds(), event.getStudentId(),
                    enrollment.getStudent().getFullName(), enrollment.getStudent().getAvatarUrl(),
                    enrollment.getCourse().getId(), enrollment.getCourse().getName());
        }).toList();
        return PageResponse.of(events, entries);
    }
}
