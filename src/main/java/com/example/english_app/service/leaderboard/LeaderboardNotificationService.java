package com.example.english_app.service.leaderboard;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.classroom.CourseLeaderboardEntryResponse;
import com.example.english_app.dto.response.classroom.CourseLeaderboardResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.CourseLeaderboardMetric;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository.RankedRow;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.leaderboard.LeaderboardSnapshotStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseLeaderboardService;
import com.example.english_app.service.leaderboard.LeaderboardNotificationComposer.Message;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The daily ranking notifications. The run ranks everyone as of now, compares with the previous day's snapshot
 * (taken by the same job), stores today's snapshot, then queues at most one global and one course notification
 * per student. Every step is safe to repeat: snapshots are replaced and notifications carry a per-day key.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LeaderboardNotificationService {

    public static final String JOB_TYPE = "DAILY_NOTIFICATION";
    static final String GLOBAL = "GLOBAL";
    static final String COURSE = "COURSE";
    private static final int USER_CHUNK = 500;
    private static final int SNAPSHOT_RETENTION_DAYS = 14;

    public record Result(int globalNotifications, int courseCount, int courseNotifications, int failedCourses) {
    }

    private record CourseCandidate(Long courseId, Message message) {
    }

    private final GlobalLeaderboardRepository globalLeaderboardRepository;
    private final CourseRepository courseRepository;
    private final CourseLeaderboardService courseLeaderboardService;
    private final UserRepository userRepository;
    private final LeaderboardSnapshotStore snapshotStore;
    private final LeaderboardJobRunStore jobRunStore;
    private final LeaderboardNotificationComposer composer;
    private final NotificationOutboxService outboxService;

    @Value("${leaderboard.notification.course-metric:XP}")
    private LeaderboardMetric courseMetric = LeaderboardMetric.XP;

    /** Runs the whole day, recording the outcome in leaderboard_job_runs; never throws. */
    public Result runDaily(LocalDate today, boolean dryRun) {
        jobRunStore.start(JOB_TYPE, today, dryRun, AppTimeZone.now());
        try {
            Result result = run(today, dryRun);
            String status = result.failedCourses() > 0 ? "PARTIAL" : "SUCCESS";
            String error = result.failedCourses() > 0 ? result.failedCourses() + " course(s) failed" : null;
            jobRunStore.finish(JOB_TYPE, today, status, result.globalNotifications(), result.courseCount(),
                    result.courseNotifications(), error, AppTimeZone.now());
            snapshotStore.deleteOlderThan(today.minusDays(SNAPSHOT_RETENTION_DAYS));
            log.info("Leaderboard daily run {}: dryRun={}, {}", today, dryRun, result);
            return result;
        } catch (Exception exception) {
            log.error("Leaderboard daily run {} failed", today, exception);
            jobRunStore.finish(JOB_TYPE, today, "FAILED", 0, 0, 0,
                    exception.getClass().getSimpleName() + ": " + exception.getMessage(), AppTimeZone.now());
            return new Result(0, 0, 0, 0);
        }
    }

    Result run(LocalDate today, boolean dryRun) {
        int global = notifyGlobal(today, dryRun);
        List<Course> courses = courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS);
        Map<Long, CourseCandidate> bestPerStudent = new HashMap<>();
        int failed = 0;
        for (Course course : courses) {
            try {
                collectCourseCandidates(course, today, bestPerStudent);
            } catch (Exception exception) {
                // One broken course must not stop everyone else's notifications.
                failed++;
                log.error("Leaderboard run: course {} skipped", course.getId(), exception);
            }
        }
        int courseNotifications = sendCourseNotifications(today, dryRun, bestPerStudent);
        return new Result(global, courses.size(), courseNotifications, failed);
    }

    private int notifyGlobal(LocalDate today, boolean dryRun) {
        LeaderboardWindow window = LeaderboardWindow.of(LeaderboardPeriod.WEEKLY, today);
        List<RankedRow> rows = globalLeaderboardRepository.findRanked(
                LeaderboardMetric.XP.name(), window.start(), window.end(), Integer.MAX_VALUE, -1L, 0);
        List<RankedEntry> entries = rows.stream()
                .map(row -> new RankedEntry(row.getStudentId(), row.getRnk().intValue(), row.getScore())).toList();

        String metric = LeaderboardMetric.XP.name();
        String period = LeaderboardPeriod.WEEKLY.name();
        LocalDate yesterday = today.minusDays(1);
        // The week resets on Monday: yesterday's ranks of a previous week say nothing about movement.
        Map<Long, Integer> previous = yesterday.isBefore(window.start())
                ? Map.of() : snapshotStore.ranksOn(GLOBAL, null, metric, period, yesterday);
        snapshotStore.replace(GLOBAL, null, metric, period, today, entries);

        List<LeaderboardStanding> standings = LeaderboardStandings.from(entries, previous);
        int queued = 0;
        for (int from = 0; from < standings.size(); from += USER_CHUNK) {
            List<LeaderboardStanding> chunk = standings.subList(from, Math.min(from + USER_CHUNK, standings.size()));
            Map<Long, User> users = usersById(chunk);
            for (LeaderboardStanding standing : chunk) {
                User user = users.get(standing.userId());
                if (!canNotify(user)) continue;
                Message message = composer.compose(standing, LeaderboardMetric.XP, null, user.getLocale()).orElse(null);
                if (message == null) continue;
                if (dryRun || outboxService.enqueue(user.getId(), NotificationType.LEADERBOARD_GLOBAL,
                        message.title(), message.body(), "leaderboard:global:" + today + ":" + user.getId(),
                        NotificationOutboxService.target("LEADERBOARD_GLOBAL"))) {
                    queued++;
                }
            }
        }
        return queued;
    }

    private void collectCourseCandidates(Course course, LocalDate today, Map<Long, CourseCandidate> bestPerStudent) {
        CourseLeaderboardResponse leaderboard = courseLeaderboardService.getLeaderboard(
                course.getId(), CourseLeaderboardMetric.valueOf(courseMetric.name()), CourseLeaderboardPeriod.COURSE, null, null);
        List<RankedEntry> entries = leaderboard.getRankings().stream()
                .map(entry -> new RankedEntry(entry.getStudentId(), entry.getRank(), scoreOf(entry))).toList();

        String metric = courseMetric.name();
        Map<Long, Integer> previous = snapshotStore.ranksOn(COURSE, course.getId(), metric, COURSE, today.minusDays(1));
        snapshotStore.replace(COURSE, course.getId(), metric, COURSE, today, entries);

        List<LeaderboardStanding> standings = LeaderboardStandings.from(entries, previous);
        Map<Long, User> users = usersById(standings);
        for (LeaderboardStanding standing : standings) {
            User user = users.get(standing.userId());
            if (!canNotify(user)) continue;
            composer.compose(standing, courseMetric, course.getName(), user.getLocale()).ifPresent(message ->
                    bestPerStudent.merge(user.getId(), new CourseCandidate(course.getId(), message),
                            (current, candidate) -> candidate.message().kind().ordinal() < current.message().kind().ordinal()
                                    ? candidate : current));
        }
    }

    private int sendCourseNotifications(LocalDate today, boolean dryRun, Map<Long, CourseCandidate> bestPerStudent) {
        int queued = 0;
        for (Map.Entry<Long, CourseCandidate> entry : bestPerStudent.entrySet()) {
            CourseCandidate candidate = entry.getValue();
            if (dryRun || outboxService.enqueue(entry.getKey(), NotificationType.LEADERBOARD_COURSE,
                    candidate.message().title(), candidate.message().body(),
                    "leaderboard:course:" + today + ":" + entry.getKey(),
                    NotificationOutboxService.target("LEADERBOARD_COURSE", "courseId", candidate.courseId()))) {
                queued++;
            }
        }
        return queued;
    }

    private long scoreOf(CourseLeaderboardEntryResponse entry) {
        return courseMetric == LeaderboardMetric.XP ? entry.getXpEarned() : entry.getStudyMinutes();
    }

    private Map<Long, User> usersById(List<LeaderboardStanding> standings) {
        return userRepository.findAllById(standings.stream().map(LeaderboardStanding::userId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    /** Anyone who left the leaderboard, switched these notifications off or lost the account is left alone. */
    private static boolean canNotify(User user) {
        return user != null
                && Boolean.TRUE.equals(user.getIsActive()) && user.getDeletedAt() == null
                && Boolean.TRUE.equals(user.getLeaderboardVisible())
                && Boolean.TRUE.equals(user.getLeaderboardNotifications());
    }
}
