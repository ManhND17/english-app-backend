package com.example.english_app.service.leaderboard;

import com.example.english_app.dto.response.leaderboard.GlobalLeaderboardResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardEntryResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardMeResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardSettingsResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardSummaryResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository.RankedRow;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.util.NameMasker;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GlobalLeaderboardService {

    static final int MAX_LIMIT = 100;
    static final int MAX_RADIUS = 5;
    private static final long NO_VIEWER = -1L;

    private final GlobalLeaderboardRepository leaderboardRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final Clock clock;

    /** Learners are strangers to each other here, so by default only the viewer (and a teacher's own students) show full names. */
    @Value("${leaderboard.global.mask-names:true}")
    private boolean maskNames = true;

    @Transactional(readOnly = true)
    public GlobalLeaderboardResponse getLeaderboard(Long viewerId, LeaderboardMetric metric,
                                                    LeaderboardPeriod period, int limit, int radius) {
        return getLeaderboard(viewerId, metric, period, null, null, limit, radius);
    }

    @Transactional(readOnly = true)
    public GlobalLeaderboardResponse getLeaderboard(Long viewerId, LeaderboardMetric metric,
                                                    LeaderboardPeriod period, LocalDate from, LocalDate to,
                                                    int limit, int radius) {
        User viewer = requireViewer(viewerId);
        int safeLimit = Math.clamp(limit, 1, MAX_LIMIT);
        boolean student = viewer.getRole() == Role.STUDENT;
        int safeRadius = student ? Math.clamp(radius, 0, MAX_RADIUS) : 0;

        LeaderboardWindow window = LeaderboardWindow.resolve(period, from, to, LocalDate.now(clock));
        List<RankedRow> rows = leaderboardRepository.findRanked(
                metric.name(), window.start(), window.end(), safeLimit, student ? viewerId : NO_VIEWER, safeRadius);

        Map<Long, User> users = userRepository.findAllById(rows.stream().map(RankedRow::getStudentId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Set<Long> teacherStudentIds = viewer.getRole() == Role.TEACHER ? studentIdsOfTeacher(viewerId) : Set.of();

        List<LeaderboardEntryResponse> top = rows.stream().filter(r -> r.getPos() <= safeLimit)
                .map(r -> toEntry(r, users.get(r.getStudentId()), viewer, teacherStudentIds)).toList();
        List<LeaderboardEntryResponse> around = rows.stream().filter(r -> r.getPos() > safeLimit)
                .map(r -> toEntry(r, users.get(r.getStudentId()), viewer, teacherStudentIds)).toList();

        return GlobalLeaderboardResponse.builder()
                .metric(metric)
                .period(period)
                .periodStart(window.start())
                .periodEnd(window.end())
                .resetsAt(window.resetsAt())
                .totalParticipants(rows.isEmpty() ? 0 : rows.getFirst().getTotal())
                .top(top)
                .around(around)
                .me(student ? buildMe(viewer, rows) : null)
                .build();
    }

    @Transactional(readOnly = true)
    public LeaderboardSummaryResponse getSummary(Long viewerId) {
        User viewer = requireViewer(viewerId);
        return LeaderboardSummaryResponse.builder()
                .visible(Boolean.TRUE.equals(viewer.getLeaderboardVisible()))
                .xpWeekly(rankOnly(viewer, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY))
                .studyTimeWeekly(rankOnly(viewer, LeaderboardMetric.STUDY_TIME, LeaderboardPeriod.WEEKLY))
                .build();
    }

    @Transactional
    public LeaderboardSettingsResponse updateSettings(Long userId, Boolean visible, Boolean notificationsEnabled) {
        User user = requireViewer(userId);
        if (visible != null) {
            user.setLeaderboardVisible(visible);
        }
        if (notificationsEnabled != null) {
            user.setLeaderboardNotifications(notificationsEnabled);
        }
        userRepository.save(user);
        return new LeaderboardSettingsResponse(
                Boolean.TRUE.equals(user.getLeaderboardVisible()),
                Boolean.TRUE.equals(user.getLeaderboardNotifications()));
    }

    private LeaderboardMeResponse rankOnly(User viewer, LeaderboardMetric metric, LeaderboardPeriod period) {
        LeaderboardWindow window = LeaderboardWindow.of(period, LocalDate.now(clock));
        List<RankedRow> rows = leaderboardRepository.findRanked(
                metric.name(), window.start(), window.end(), 0, viewer.getId(), 0);
        return buildMe(viewer, rows);
    }

    private LeaderboardMeResponse buildMe(User viewer, List<RankedRow> rows) {
        if (!Boolean.TRUE.equals(viewer.getLeaderboardVisible())) {
            return LeaderboardMeResponse.builder().hidden(true).build();
        }
        RankedRow mine = rows.stream().filter(r -> r.getStudentId().equals(viewer.getId())).findFirst().orElse(null);
        if (mine == null) {
            return LeaderboardMeResponse.builder().build();
        }
        // Rows are ordered by position, so the last row above the viewer with a strictly better score is the nearest one.
        Long gap = rows.stream()
                .filter(r -> r.getPos() < mine.getPos() && r.getScore() > mine.getScore())
                .reduce((first, second) -> second)
                .map(r -> r.getScore() - mine.getScore())
                .orElse(null);
        return LeaderboardMeResponse.builder()
                .rank(mine.getRnk().intValue())
                .score(mine.getScore())
                .gapToNext(gap)
                .build();
    }

    private LeaderboardEntryResponse toEntry(RankedRow row, User user, User viewer, Set<Long> teacherStudentIds) {
        boolean self = user.getId().equals(viewer.getId());
        boolean myStudent = teacherStudentIds.contains(user.getId());
        boolean showFull = !maskNames || self || myStudent || viewer.getRole() == Role.ADMIN;
        return LeaderboardEntryResponse.builder()
                .rank(row.getRnk().intValue())
                .userId(user.getId())
                .displayName(showFull ? user.getFullName() : NameMasker.mask(user.getFullName()))
                .avatarUrl(showFull ? user.getAvatarUrl() : null)
                .score(row.getScore())
                .currentViewer(self)
                .myStudent(myStudent)
                .build();
    }

    private Set<Long> studentIdsOfTeacher(Long teacherId) {
        List<Long> courseIds = courseRepository.findByTeacherIdOrderByIdAsc(teacherId).stream().map(Course::getId).toList();
        if (courseIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> ids = new HashSet<>();
        for (CourseStudent cs : courseStudentRepository.findActiveInCourses(courseIds)) {
            ids.add(cs.getStudent().getId());
        }
        return ids;
    }

    private User requireViewer(Long viewerId) {
        if (viewerId == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        return userRepository.findById(viewerId).orElseThrow(ErrorCode.UNAUTHORIZED::toException);
    }
}
