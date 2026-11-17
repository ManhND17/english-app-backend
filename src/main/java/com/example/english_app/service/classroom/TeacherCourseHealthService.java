package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.CourseHealth;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.CourseLiveAttendance;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.LiveAttendanceStatus;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository.GradedScore;
import com.example.english_app.repository.classroom.CourseLiveAttendanceRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.service.classroom.TeacherDashboardService.Flagged;
import com.example.english_app.service.classroom.TeacherDashboardService.Scope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One health row per course of the teacher overview, in a fixed number of queries whatever the number of courses:
 * who studied lately, on-time submissions, the current week's plan, live attendance, scores and flagged students.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherCourseHealthService {

    static final int ACTIVE_DAYS = 7;
    static final int WINDOW_DAYS = TeacherDashboardService.WINDOW_DAYS;

    private final TeacherDashboardService dashboardService;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final StudentDailyActivityRepository dailyActivityRepository;
    private final CourseWeekActivityRepository activityRepository;
    private final CourseLiveAttendanceRepository attendanceRepository;

    public List<CourseHealth> courseHealth(Scope scope) {
        return courseHealth(scope, AppTimeZone.now());
    }

    List<CourseHealth> courseHealth(Scope scope, LocalDateTime now) {
        if (scope.courseIds().isEmpty()) return List.of();
        LocalDate today = now.toLocalDate();
        Map<Long, List<CourseStudent>> enrolled = scope.activeEnrollments().stream()
                .collect(Collectors.groupingBy(cs -> cs.getCourse().getId()));

        Set<Long> studentIds = scope.activeStudentIds();
        Map<Long, LocalDate> lastActive = new HashMap<>();
        if (!studentIds.isEmpty()) {
            dailyActivityRepository.findLastActiveDays(studentIds).forEach(row -> lastActive.put(row.studentId(), row.day()));
        }
        Map<Long, long[]> onTime = onTime(scope, enrolled, now);
        Map<Long, long[]> weekPlan = weekPlan(scope, enrolled, today);
        Map<Long, long[]> live = liveAttendance(scope, enrolled, now);
        Map<Long, double[]> scores = scores(scope, now);
        Map<Long, Set<Long>> atRisk = new HashMap<>();
        for (Flagged flagged : dashboardService.flaggedEnrollments(scope, now)) {
            atRisk.computeIfAbsent(flagged.enrollment().getCourse().getId(), id -> new HashSet<>())
                    .add(flagged.enrollment().getStudent().getId());
        }

        LocalDate activeSince = today.minusDays(ACTIVE_DAYS - 1L);
        return scope.courses().stream().map(course -> {
            Long id = course.getId();
            List<CourseStudent> students = enrolled.getOrDefault(id, List.of());
            long active = students.stream()
                    .map(cs -> lastActive.get(cs.getStudent().getId()))
                    .filter(day -> day != null && !day.isBefore(activeSince))
                    .count();
            double[] score = scores.getOrDefault(id, new double[4]);
            return new CourseHealth(id, course.getName(), students.size(), active, rate(onTime.get(id)),
                    rate(weekPlan.get(id)), rate(live.get(id)), average(score[0], score[1]), average(score[2], score[3]),
                    atRisk.getOrDefault(id, Set.of()).size());
        }).toList();
    }

    /** Per course {on time, due}: each deadline of the last 30 days times the students enrolled before it. */
    private Map<Long, long[]> onTime(Scope scope, Map<Long, List<CourseStudent>> enrolled, LocalDateTime now) {
        List<Assignment> due = assignmentRepository.findByCourseIdInAndDeadlineAtBetween(scope.courseIds(),
                now.minusDays(WINDOW_DAYS), now);
        Map<Long, long[]> result = new HashMap<>();
        if (due.isEmpty()) return result;
        Map<String, LocalDateTime> submittedAt = new HashMap<>();
        submissionRepository.findSubmissionTimes(due.stream().map(Assignment::getId).toList())
                .forEach(row -> submittedAt.put(key(row.assignmentId(), row.studentId()), row.submittedAt()));
        for (Assignment assignment : due) {
            Long courseId = assignment.getCourse().getId();
            long[] counts = result.computeIfAbsent(courseId, id -> new long[2]);
            for (CourseStudent enrollment : enrolled.getOrDefault(courseId, List.of())) {
                if (enrollment.getJoinedAt() != null && !enrollment.getJoinedAt().isBefore(assignment.getDeadlineAt())) continue;
                counts[1]++;
                LocalDateTime at = submittedAt.get(key(assignment.getId(), enrollment.getStudent().getId()));
                if (at != null && !at.isAfter(assignment.getDeadlineAt())) counts[0]++;
            }
        }
        return result;
    }

    /**
     * Per course {submitted, expected} over the activities of the week started in the last 7 days whose day has come:
     * each such activity times the course's active students.
     */
    private Map<Long, long[]> weekPlan(Scope scope, Map<Long, List<CourseStudent>> enrolled, LocalDate today) {
        List<CourseWeekActivity> started = activityRepository
                .findAssignedInPublishedWeeksStartingBetween(scope.courseIds(), today.minusDays(6), today).stream()
                .filter(activity -> !activity.getWeek().getStartDate().plusDays(activity.getDayOfWeek() - 1L).isAfter(today))
                .toList();
        Map<Long, long[]> result = new HashMap<>();
        if (started.isEmpty()) return result;
        Set<String> submitted = new HashSet<>();
        submissionRepository.findSubmitters(started.stream().map(a -> a.getAssignment().getId()).toList())
                .forEach(row -> submitted.add(key(row.assignmentId(), row.studentId())));
        for (CourseWeekActivity activity : started) {
            Long courseId = activity.getWeek().getCourse().getId();
            long[] counts = result.computeIfAbsent(courseId, id -> new long[2]);
            for (CourseStudent enrollment : enrolled.getOrDefault(courseId, List.of())) {
                counts[1]++;
                if (submitted.contains(key(activity.getAssignment().getId(), enrollment.getStudent().getId()))) counts[0]++;
            }
        }
        return result;
    }

    /**
     * Per course {present, expected} over the live sessions held in the last 30 days: students enrolled before the
     * session, minus the excused; present = on time or late.
     */
    private Map<Long, long[]> liveAttendance(Scope scope, Map<Long, List<CourseStudent>> enrolled, LocalDateTime now) {
        List<CourseWeekActivity> held = activityRepository
                .findLiveSessionsStartingBetween(scope.courseIds(), now.minusDays(WINDOW_DAYS), now).stream()
                .filter(session -> session.getLiveStatus() != CourseLiveStatus.CANCELLED)
                .toList();
        Map<Long, long[]> result = new HashMap<>();
        if (held.isEmpty()) return result;
        Map<String, LiveAttendanceStatus> attendance = new HashMap<>();
        for (CourseLiveAttendance row : attendanceRepository.findByActivityIdIn(held.stream().map(CourseWeekActivity::getId).toList())) {
            attendance.put(key(row.getActivity().getId(), row.getStudent().getId()), row.getStatus());
        }
        for (CourseWeekActivity session : held) {
            Long courseId = session.getWeek().getCourse().getId();
            long[] counts = result.computeIfAbsent(courseId, id -> new long[2]);
            for (CourseStudent enrollment : enrolled.getOrDefault(courseId, List.of())) {
                if (enrollment.getJoinedAt() != null && enrollment.getJoinedAt().isAfter(session.getExactStartsAt())) continue;
                LiveAttendanceStatus status = attendance.get(key(session.getId(), enrollment.getStudent().getId()));
                if (status == LiveAttendanceStatus.EXCUSED) continue;
                counts[1]++;
                if (status == LiveAttendanceStatus.ON_TIME || status == LiveAttendanceStatus.LATE) counts[0]++;
            }
        }
        return result;
    }

    /** Per course {sum, count} of the last 30 days, then of the 30 before. */
    private Map<Long, double[]> scores(Scope scope, LocalDateTime now) {
        LocalDateTime currentFrom = now.minusDays(WINDOW_DAYS);
        Map<Long, double[]> result = new HashMap<>();
        for (GradedScore graded : submissionRepository.findGradedScores(scope.courseIds(), now.minusDays(2L * WINDOW_DAYS))) {
            double[] sums = result.computeIfAbsent(graded.courseId(), id -> new double[4]);
            int at = graded.gradedAt().isBefore(currentFrom) ? 2 : 0;
            sums[at] += graded.score().doubleValue();
            sums[at + 1]++;
        }
        return result;
    }

    private static Integer rate(long[] counts) {
        return counts == null || counts[1] == 0 ? null : (int) Math.round(100.0 * counts[0] / counts[1]);
    }

    private static Integer average(double sum, double count) {
        return count == 0 ? null : (int) Math.round(sum / count);
    }

    private static String key(Long a, Long b) {
        return a + ":" + b;
    }
}
