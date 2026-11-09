package com.example.english_app.service.leaderboard;

import com.example.english_app.dto.response.leaderboard.GlobalLeaderboardResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardEntryResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository.RankedRow;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("GlobalLeaderboardService Unit Tests")
class GlobalLeaderboardServiceTest {

    private static final java.time.Clock CLOCK = java.time.Clock.fixed(java.time.Instant.parse("2026-11-11T03:00:00Z"), com.example.english_app.config.AppTimeZone.ZONE);
    private final GlobalLeaderboardRepository leaderboardRepository = mock(GlobalLeaderboardRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CourseRepository courseRepository = mock(CourseRepository.class);
    private final CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
    private final GlobalLeaderboardService service = new GlobalLeaderboardService(
            leaderboardRepository, userRepository, courseRepository, courseStudentRepository, CLOCK);

    private final User an = user(1L, "Nguyen Van An", Role.STUDENT);
    private final User binh = user(2L, "Tran Thi Binh", Role.STUDENT);
    private final User cuong = user(3L, "Le Van Cuong", Role.STUDENT);

    private static User user(Long id, String name, Role role) {
        return User.builder().id(id).fullName(name).email(id + "@x.com").role(role).avatarUrl("http://img/" + id).build();
    }

    private static RankedRow row(long studentId, long score, long rnk, long pos, long total) {
        RankedRow row = mock(RankedRow.class);
        when(row.getStudentId()).thenReturn(studentId);
        when(row.getScore()).thenReturn(score);
        when(row.getRnk()).thenReturn(rnk);
        when(row.getPos()).thenReturn(pos);
        when(row.getTotal()).thenReturn(total);
        return row;
    }

    private void givenRows(Long viewerId, User viewer, RankedRow... rows) {
        when(userRepository.findById(viewerId)).thenReturn(Optional.of(viewer));
        when(leaderboardRepository.findRanked(any(), any(), any(), anyInt(), anyLong(), anyInt())).thenReturn(List.of(rows));
        when(userRepository.findAllById(any())).thenReturn(List.of(an, binh, cuong));
    }

    @Test
    @DisplayName("Học viên thấy tên mình đầy đủ, tên người khác bị rút gọn và không lộ avatar")
    void student_seesOwnNameAndMaskedPeers() {
        givenRows(2L, binh, row(1L, 100, 1, 1, 3), row(2L, 80, 2, 2, 3), row(3L, 10, 3, 3, 3));

        GlobalLeaderboardResponse res = service.getLeaderboard(2L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 50, 3);

        LeaderboardEntryResponse first = res.getTop().get(0);
        assertEquals("N. V. An", first.getDisplayName());
        assertNull(first.getAvatarUrl());
        LeaderboardEntryResponse self = res.getTop().get(1);
        assertEquals("Tran Thi Binh", self.getDisplayName());
        assertTrue(self.isCurrentViewer());
        assertEquals(3, res.getTotalParticipants());
    }

    @Test
    @DisplayName("gapToNext là chênh lệch với người đứng ngay trên có điểm cao hơn, bỏ qua người bằng điểm")
    void me_gapSkipsTiedRows() {
        givenRows(3L, cuong, row(1L, 100, 1, 1, 3), row(2L, 50, 2, 2, 3), row(3L, 50, 2, 3, 3));

        GlobalLeaderboardResponse res = service.getLeaderboard(3L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 50, 3);

        assertEquals(2, res.getMe().getRank());
        assertEquals(50L, res.getMe().getGapToNext());
    }

    @Test
    @DisplayName("Hạng nhất không có gapToNext")
    void me_firstPlaceHasNoGap() {
        givenRows(1L, an, row(1L, 100, 1, 1, 2), row(2L, 50, 2, 2, 2));

        assertNull(service.getLeaderboard(1L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 50, 3).getMe().getGapToNext());
    }

    @Test
    @DisplayName("Học viên chưa có điểm: rank null, không hidden")
    void me_withoutScoreHasNoRank() {
        givenRows(1L, an, row(2L, 50, 1, 1, 1));

        var me = service.getLeaderboard(1L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 50, 3).getMe();

        assertNull(me.getRank());
        assertFalse(me.isHidden());
    }

    @Test
    @DisplayName("Học viên đã ẩn khỏi bảng xếp hạng nhận hidden=true")
    void me_hiddenWhenOptedOut() {
        an.setLeaderboardVisible(false);
        givenRows(1L, an, row(2L, 50, 1, 1, 1));

        assertTrue(service.getLeaderboard(1L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 50, 3).getMe().isHidden());
    }

    @Test
    @DisplayName("Người xung quanh nằm ngoài top được tách vào around")
    void around_containsRowsBeyondLimit() {
        givenRows(3L, cuong, row(1L, 100, 1, 1, 3), row(2L, 50, 2, 2, 3), row(3L, 10, 3, 3, 3));

        GlobalLeaderboardResponse res = service.getLeaderboard(3L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 1, 3);

        assertEquals(1, res.getTop().size());
        assertEquals(2, res.getAround().size());
    }

    @Test
    @DisplayName("Giáo viên: không có me, học viên của mình hiện tên đầy đủ và được đánh dấu")
    void teacher_seesOwnStudentsUnmasked() {
        User teacher = user(9L, "Co Giao", Role.TEACHER);
        Course course = Course.builder().id(5L).build();
        when(courseRepository.findByTeacherIdOrderByIdAsc(9L)).thenReturn(List.of(course));
        when(courseStudentRepository.findActiveInCourses(List.of(5L)))
                .thenReturn(List.of(CourseStudent.builder().course(course).student(an).build()));
        givenRows(9L, teacher, row(1L, 100, 1, 1, 2), row(2L, 50, 2, 2, 2));

        GlobalLeaderboardResponse res = service.getLeaderboard(9L, LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, 50, 3);

        assertNull(res.getMe());
        assertTrue(res.getAround().isEmpty());
        assertEquals("Nguyen Van An", res.getTop().get(0).getDisplayName());
        assertTrue(res.getTop().get(0).isMyStudent());
        assertEquals("T. T. Binh", res.getTop().get(1).getDisplayName());
        assertFalse(res.getTop().get(1).isMyStudent());
        verify(leaderboardRepository).findRanked(eq("XP"), any(), any(), eq(50), eq(-1L), eq(0));
    }

    @Test
    @DisplayName("limit và radius bị chặn ở mức tối đa")
    void limitAndRadiusAreClamped() {
        givenRows(1L, an);

        service.getLeaderboard(1L, LeaderboardMetric.STUDY_TIME, LeaderboardPeriod.MONTHLY, 10_000, 99);

        verify(leaderboardRepository).findRanked(eq("STUDY_TIME"), any(), any(), eq(100), eq(1L), eq(5));
    }
}
