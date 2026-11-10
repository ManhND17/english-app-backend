package com.example.english_app.service.leaderboard;

import com.example.english_app.dto.response.classroom.CourseLeaderboardEntryResponse;
import com.example.english_app.dto.response.classroom.CourseLeaderboardResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.CourseLeaderboardMetric;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository.RankedRow;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.leaderboard.LeaderboardSnapshotStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseLeaderboardService;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("LeaderboardNotificationService Unit Tests")
class LeaderboardNotificationServiceTest {

    // 2026-11-11 is a Wednesday, so the week started on 2026-11-09.
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 11, 11);
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);

    private final GlobalLeaderboardRepository globalRepository = mock(GlobalLeaderboardRepository.class);
    private final CourseRepository courseRepository = mock(CourseRepository.class);
    private final CourseLeaderboardService courseLeaderboardService = mock(CourseLeaderboardService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final LeaderboardSnapshotStore snapshotStore = mock(LeaderboardSnapshotStore.class);
    private final LeaderboardJobRunStore jobRunStore = mock(LeaderboardJobRunStore.class);
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private final LeaderboardNotificationService service = new LeaderboardNotificationService(
            globalRepository, courseRepository, courseLeaderboardService, userRepository, snapshotStore, jobRunStore,
            new LeaderboardNotificationComposer(), outbox);

    @BeforeEach
    void enqueueSucceeds() {
        when(outbox.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(true);
    }

    private static User user(long id) {
        return User.builder().id(id).fullName("U" + id).email(id + "@x.com").locale("vi").build();
    }

    private static RankedRow row(long studentId, long score, long rnk, long total) {
        RankedRow row = mock(RankedRow.class);
        when(row.getStudentId()).thenReturn(studentId);
        when(row.getScore()).thenReturn(score);
        when(row.getRnk()).thenReturn(rnk);
        when(row.getPos()).thenReturn(rnk);
        when(row.getTotal()).thenReturn(total);
        return row;
    }

    private void givenGlobalRows(RankedRow... rows) {
        when(globalRepository.findRanked(eq("XP"), any(), any(), anyInt(), anyLong(), anyInt())).thenReturn(List.of(rows));
    }

    private void givenUsers(User... users) {
        when(userRepository.findAllById(any())).thenReturn(List.of(users));
    }

    private static CourseLeaderboardEntryResponse entry(long studentId, int rank, long xp) {
        return CourseLeaderboardEntryResponse.builder().studentId(studentId).rank(rank).xpEarned(xp).build();
    }

    private Course givenCourse(long id, String name, CourseLeaderboardEntryResponse... entries) {
        Course course = Course.builder().id(id).name(name).status(CourseStatus.IN_PROGRESS).build();
        when(courseLeaderboardService.getLeaderboard(eq(id), eq(CourseLeaderboardMetric.XP),
                eq(CourseLeaderboardPeriod.COURSE), isNull(), isNull()))
                .thenReturn(CourseLeaderboardResponse.builder().courseId(id).courseName(name).rankings(List.of(entries)).build());
        return course;
    }

    @Test
    @DisplayName("Thông báo toàn hệ thống: một thông báo mỗi người, khóa idempotent theo ngày")
    void global_enqueuesOnePerStudentWithDailyKey() {
        givenGlobalRows(row(1L, 900, 1, 3), row(2L, 500, 2, 3), row(3L, 100, 3, 3));
        givenUsers(user(1L), user(2L), user(3L));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of());

        var result = service.run(WEDNESDAY, false);

        assertEquals(3, result.globalNotifications());
        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(outbox, times(3)).enqueue(anyLong(), eq(NotificationType.LEADERBOARD_GLOBAL), anyString(), anyString(),
                keys.capture(), any());
        assertTrue(keys.getAllValues().contains("leaderboard:global:2026-11-11:2"));
    }

    @Test
    @DisplayName("Chạy lại: thông báo đã có (enqueue trả false) không bị đếm lại")
    void rerun_doesNotCountDuplicates() {
        givenGlobalRows(row(1L, 900, 1, 3), row(2L, 500, 2, 3), row(3L, 100, 3, 3));
        givenUsers(user(1L), user(2L), user(3L));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of());
        when(outbox.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(false);

        assertEquals(0, service.run(WEDNESDAY, false).globalNotifications());
    }

    @Test
    @DisplayName("Dry-run: vẫn lưu snapshot và đếm số sẽ gửi, nhưng không enqueue")
    void dryRun_snapshotsButDoesNotEnqueue() {
        givenGlobalRows(row(1L, 900, 1, 3), row(2L, 500, 2, 3), row(3L, 100, 3, 3));
        givenUsers(user(1L), user(2L), user(3L));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of());

        var result = service.run(WEDNESDAY, true);

        assertEquals(3, result.globalNotifications());
        verifyNoInteractions(outbox);
        verify(snapshotStore).replace(eq("GLOBAL"), isNull(), eq("XP"), eq("WEEKLY"), eq(WEDNESDAY), anyList());
    }

    @Test
    @DisplayName("Người tắt thông báo hoặc đã rời bảng xếp hạng không nhận gì")
    void optedOutUsersAreSkipped() {
        User muted = user(1L);
        muted.setLeaderboardNotifications(false);
        User hidden = user(2L);
        hidden.setLeaderboardVisible(false);
        givenGlobalRows(row(1L, 900, 1, 3), row(2L, 500, 2, 3), row(3L, 100, 3, 3));
        givenUsers(muted, hidden, user(3L));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of());

        assertEquals(1, service.run(WEDNESDAY, false).globalNotifications());
        verify(outbox).enqueue(eq(3L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("Ngày thứ Hai không so sánh với snapshot của tuần trước")
    void monday_ignoresLastWeeksSnapshot() {
        givenGlobalRows(row(1L, 900, 1, 3));
        givenUsers(user(1L));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of());

        service.run(MONDAY, false);

        verify(snapshotStore, never()).ranksOn(eq("GLOBAL"), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Giữa tuần so sánh với snapshot của hôm qua")
    void midWeek_comparesWithYesterdaysSnapshot() {
        givenGlobalRows(row(1L, 900, 1, 3), row(2L, 500, 2, 3), row(3L, 100, 3, 3));
        givenUsers(user(1L), user(2L), user(3L));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of());
        when(snapshotStore.ranksOn("GLOBAL", null, "XP", "WEEKLY", WEDNESDAY.minusDays(1))).thenReturn(Map.of(1L, 4));

        service.run(WEDNESDAY, false);

        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(outbox).enqueue(eq(1L), eq(NotificationType.LEADERBOARD_GLOBAL), anyString(), bodies.capture(), anyString(), any());
        assertTrue(bodies.getValue().contains("tăng 3 hạng"));
    }

    @Test
    @DisplayName("Học viên ở nhiều khóa chỉ nhận một thông báo khóa học: loại có ưu tiên cao nhất")
    void course_picksHighestPriorityAcrossCourses() {
        givenGlobalRows();
        // Course 1: student 5 is first of 4 (podium). Course 2: student 5 is far from podium but is nearly passing.
        Course c1 = givenCourse(1L, "Lop A", entry(5L, 1, 900), entry(6L, 2, 500), entry(7L, 3, 100), entry(8L, 4, 50));
        Course c2 = givenCourse(2L, "Lop B", entry(9L, 1, 900), entry(10L, 2, 800), entry(11L, 3, 700), entry(12L, 4, 600),
                entry(13L, 5, 100), entry(5L, 6, 95));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of(c1, c2));
        givenUsers(user(5L), user(6L), user(7L), user(8L), user(9L), user(10L), user(11L), user(12L), user(13L));

        var result = service.run(WEDNESDAY, false);

        ArgumentCaptor<String> bodies = ArgumentCaptor.forClass(String.class);
        verify(outbox).enqueue(eq(5L), eq(NotificationType.LEADERBOARD_COURSE), anyString(), bodies.capture(),
                eq("leaderboard:course:2026-11-11:5"), any());
        // Student 5 has two candidate messages (podium in Lop A, near-pass in Lop B); near-pass ranks higher.
        assertTrue(bodies.getValue().contains("Lop B"));
        assertTrue(result.courseNotifications() >= 1);
        verify(outbox, times(1)).enqueue(eq(5L), eq(NotificationType.LEADERBOARD_COURSE), anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("Một khóa lỗi không làm dừng các khóa khác; kết quả báo số khóa lỗi")
    void course_failureIsIsolated() {
        givenGlobalRows();
        Course broken = Course.builder().id(1L).name("Hong").status(CourseStatus.IN_PROGRESS).build();
        when(courseLeaderboardService.getLeaderboard(eq(1L), any(), any(), any(), any())).thenThrow(new IllegalStateException("boom"));
        Course ok = givenCourse(2L, "Tot", entry(5L, 1, 900), entry(6L, 2, 500), entry(7L, 3, 100));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of(broken, ok));
        givenUsers(user(5L), user(6L), user(7L));

        var result = service.run(WEDNESDAY, false);

        assertEquals(1, result.failedCourses());
        assertEquals(2, result.courseCount());
        assertTrue(result.courseNotifications() > 0);
    }

    @Test
    @DisplayName("runDaily ghi trạng thái PARTIAL khi có khóa lỗi và FAILED khi cả lần chạy lỗi, không ném exception")
    void runDaily_recordsOutcome() {
        givenGlobalRows();
        Course broken = Course.builder().id(1L).name("Hong").status(CourseStatus.IN_PROGRESS).build();
        when(courseLeaderboardService.getLeaderboard(eq(1L), any(), any(), any(), any())).thenThrow(new IllegalStateException("boom"));
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of(broken));
        givenUsers();

        service.runDaily(WEDNESDAY, false);

        verify(jobRunStore).finish(eq("DAILY_NOTIFICATION"), eq(WEDNESDAY), eq("PARTIAL"), anyInt(), anyInt(), anyInt(), anyString(), any());

        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenThrow(new IllegalStateException("db down"));
        assertDoesNotThrow(() -> service.runDaily(WEDNESDAY, false));
        verify(jobRunStore).finish(eq("DAILY_NOTIFICATION"), eq(WEDNESDAY), eq("FAILED"), eq(0), eq(0), eq(0), contains("db down"), any());
    }

    @Test
    @DisplayName("Metric XP của khóa lấy từ xpEarned, STUDY_TIME lấy từ studyMinutes")
    void courseMetricSelectsScoreField() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "courseMetric", LeaderboardMetric.STUDY_TIME);
        givenGlobalRows();
        Course course = Course.builder().id(3L).name("Lop C").status(CourseStatus.IN_PROGRESS).build();
        when(courseLeaderboardService.getLeaderboard(eq(3L), eq(CourseLeaderboardMetric.STUDY_TIME), any(), any(), any()))
                .thenReturn(CourseLeaderboardResponse.builder().rankings(List.of(
                        CourseLeaderboardEntryResponse.builder().studentId(5L).rank(1).studyMinutes(90).xpEarned(0).build(),
                        CourseLeaderboardEntryResponse.builder().studentId(6L).rank(2).studyMinutes(60).xpEarned(0).build(),
                        CourseLeaderboardEntryResponse.builder().studentId(7L).rank(3).studyMinutes(30).xpEarned(0).build())).build());
        when(courseRepository.findByStatusAndIsActiveTrue(CourseStatus.IN_PROGRESS)).thenReturn(List.of(course));
        givenUsers(user(5L), user(6L), user(7L));

        assertTrue(service.run(WEDNESDAY, false).courseNotifications() > 0);
    }
}
