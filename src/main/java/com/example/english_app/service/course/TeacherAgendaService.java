package com.example.english_app.service.course;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.Agenda;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.AgendaItem;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.AgendaItemType;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.CourseReviewStatus;
import com.example.english_app.repository.course.AssignmentExtensionRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository.StatusCount;
import com.example.english_app.repository.course.CourseReviewRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.service.course.TeacherDashboardService.Scope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The "to do today" tiles and the week ahead of the teacher overview. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherAgendaService {

    /** How far ahead deadlines, live sessions and reviews due soon are looked for. */
    static final int AHEAD_DAYS = 7;
    static final int SCHEDULE_DAYS = 7;
    private static final List<CourseReviewStatus> OPEN_REVIEWS = List.of(CourseReviewStatus.PENDING, CourseReviewStatus.DRAFT);

    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final AssignmentExtensionRepository extensionRepository;
    private final CourseReviewRepository reviewRepository;
    private final CourseWeekActivityRepository activityRepository;

    public Agenda agenda(Scope scope) {
        return agenda(scope, AppTimeZone.now());
    }

    /** Cancelled live sessions are left out; today's sessions include those already over. */
    Agenda agenda(Scope scope, LocalDateTime now) {
        List<Long> courseIds = scope.courseIds();
        if (courseIds.isEmpty()) return new Agenda(0, 0, 0, 0, 0, List.of(), List.of());

        long pending = 0;
        long pendingLate = 0;
        for (StatusCount row : submissionRepository.countUngradedByStatus(courseIds)) {
            long total = row.total() == null ? 0 : row.total();
            pending += total;
            if (row.status() == AssignmentSubmissionStatus.LATE) pendingLate += total;
        }
        LocalDateTime horizon = now.plusDays(AHEAD_DAYS);
        long overdue = reviewRepository.countByCourseIdsAndStatusInDueBefore(courseIds, OPEN_REVIEWS, now);
        long dueSoon = reviewRepository.countByCourseIdsAndStatusInDueBefore(courseIds, OPEN_REVIEWS, horizon) - overdue;

        LocalDate today = now.toLocalDate();
        List<CourseWeekActivity> sessions = activityRepository
                .findLiveSessionsStartingBetween(courseIds, today.atStartOfDay(), horizon).stream()
                .filter(session -> session.getLiveStatus() != CourseLiveStatus.CANCELLED)
                .toList();
        List<AgendaItem> liveToday = sessions.stream()
                .filter(session -> session.getExactStartsAt().toLocalDate().equals(today))
                .map(TeacherAgendaService::live)
                .toList();
        List<AgendaItem> upcoming = new ArrayList<>(sessions.stream()
                .filter(session -> !session.getExactStartsAt().isBefore(now))
                .map(TeacherAgendaService::live)
                .toList());
        upcoming.addAll(deadlines(scope, now, horizon));
        upcoming.sort(Comparator.comparing(AgendaItem::at));

        return new Agenda(pending, pendingLate, extensionRepository.countPendingByCourseIds(courseIds), overdue, dueSoon,
                liveToday, upcoming);
    }

    /** {@code from} defaults to this week's Monday. */
    public WeekSchedule schedule(Scope scope, LocalDate from) {
        return scheduleFrom(scope, from != null ? from : thisMonday());
    }

    /** Only live sessions, for courses given by id (a scheduler looking at another teacher's week). */
    public WeekSchedule liveSchedule(Collection<Long> courseIds, LocalDate from) {
        return liveScheduleFrom(courseIds, from != null ? from : thisMonday());
    }

    private static LocalDate thisMonday() {
        return AppTimeZone.now().toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private WeekSchedule scheduleFrom(Scope scope, LocalDate from) {
        if (scope.courseIds().isEmpty()) {
            return new WeekSchedule(from, from.plusDays(SCHEDULE_DAYS - 1L), List.of());
        }
        List<AgendaItem> items = new ArrayList<>(liveScheduleFrom(scope.courseIds(), from).items());
        items.addAll(deadlines(scope, from.atStartOfDay(), from.plusDays(SCHEDULE_DAYS).atStartOfDay().minusNanos(1)));
        items.sort(Comparator.comparing(AgendaItem::at));
        return new WeekSchedule(from, from.plusDays(SCHEDULE_DAYS - 1L), items);
    }

    private WeekSchedule liveScheduleFrom(Collection<Long> courseIds, LocalDate from) {
        List<AgendaItem> items = courseIds.isEmpty() ? List.of() : activityRepository
                .findLiveSessionsStartingBetween(courseIds, from.atStartOfDay(),
                        from.plusDays(SCHEDULE_DAYS).atStartOfDay())
                .stream()
                .map(TeacherAgendaService::live)
                .toList();
        return new WeekSchedule(from, from.plusDays(SCHEDULE_DAYS - 1L), items);
    }

    /** Deadlines in [now, horizon], with how many of the course's active students already submitted. */
    private List<AgendaItem> deadlines(Scope scope, LocalDateTime now, LocalDateTime horizon) {
        List<Assignment> assignments = assignmentRepository.findByCourseIdInAndDeadlineAtBetween(scope.courseIds(), now, horizon);
        if (assignments.isEmpty()) return List.of();
        Map<Long, Course> courses = scope.courses().stream().collect(Collectors.toMap(Course::getId, Function.identity()));
        Map<Long, Set<Long>> activeByCourse = new HashMap<>();
        scope.activeEnrollments().forEach(cs -> activeByCourse
                .computeIfAbsent(cs.getCourse().getId(), id -> new HashSet<>()).add(cs.getStudent().getId()));
        Map<Long, Long> submitted = new HashMap<>();
        Map<Long, Long> courseOf = assignments.stream()
                .collect(Collectors.toMap(Assignment::getId, a -> a.getCourse().getId()));
        submissionRepository.findSubmitters(courseOf.keySet()).forEach(row -> {
            if (activeByCourse.getOrDefault(courseOf.get(row.assignmentId()), Set.of()).contains(row.studentId())) {
                submitted.merge(row.assignmentId(), 1L, Long::sum);
            }
        });
        return assignments.stream().map(assignment -> {
            Long courseId = assignment.getCourse().getId();
            Course course = courses.get(courseId);
            return new AgendaItem(AgendaItemType.DEADLINE, assignment.getId(), courseId,
                    course == null ? null : course.getName(), assignment.getTitle(), assignment.getDeadlineAt(),
                    null, null, null, submitted.getOrDefault(assignment.getId(), 0L),
                    (long) activeByCourse.getOrDefault(courseId, Set.of()).size());
        }).toList();
    }

    private static AgendaItem live(CourseWeekActivity session) {
        Course course = session.getWeek().getCourse();
        Short duration = session.getLiveDurationMinutes();
        return new AgendaItem(AgendaItemType.LIVE_SESSION, session.getId(), course.getId(), course.getName(),
                session.getTitle(), session.getExactStartsAt(), duration == null ? null : duration.intValue(),
                session.getLiveMeetingUrl(), session.getLiveStatus(), null, null);
    }
}
