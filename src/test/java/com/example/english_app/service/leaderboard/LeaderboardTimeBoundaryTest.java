package com.example.english_app.service.leaderboard;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The servers run in UTC while the business day is Ho Chi Minh time (UTC+7), so "which week is it" changes at
 * 17:00 UTC on Sunday. These tests pin that behaviour at the edges, whatever the JVM default zone is.
 */
@DisplayName("Leaderboard time boundary tests (Asia/Ho_Chi_Minh)")
class LeaderboardTimeBoundaryTest {

    private final GlobalLeaderboardRepository repository = mock(GlobalLeaderboardRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);

    private LocalDate[] windowAt(String utcInstant, LeaderboardPeriod period) {
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            User student = User.builder().id(1L).role(Role.STUDENT).fullName("An").build();
            when(userRepository.findById(1L)).thenReturn(Optional.of(student));
            when(repository.findRanked(any(), any(), any(), anyInt(), anyLong(), anyInt())).thenReturn(List.of());
            GlobalLeaderboardService service = new GlobalLeaderboardService(repository, userRepository,
                    mock(CourseRepository.class), mock(CourseStudentRepository.class),
                    Clock.fixed(Instant.parse(utcInstant), AppTimeZone.ZONE));

            service.getLeaderboard(1L, LeaderboardMetric.XP, period, 10, 0);

            ArgumentCaptor<LocalDate> from = ArgumentCaptor.forClass(LocalDate.class);
            ArgumentCaptor<LocalDate> to = ArgumentCaptor.forClass(LocalDate.class);
            verify(repository).findRanked(eq("XP"), from.capture(), to.capture(), anyInt(), anyLong(), anyInt());
            return new LocalDate[]{from.getValue(), to.getValue()};
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    @DisplayName("Chủ nhật 23:59:59 giờ VN vẫn thuộc tuần cũ")
    void sundayJustBeforeMidnightIsStillTheOldWeek() {
        // 2026-11-15 is a Sunday; 16:59:59 UTC is 23:59:59 in Ho Chi Minh
        LocalDate[] window = windowAt("2026-11-15T16:59:59Z", LeaderboardPeriod.WEEKLY);

        assertEquals(LocalDate.of(2026, 11, 9), window[0]);
        assertEquals(LocalDate.of(2026, 11, 15), window[1]);
    }

    @Test
    @DisplayName("Thứ Hai 00:00:01 giờ VN đã sang tuần mới, dù UTC vẫn là Chủ nhật")
    void mondayJustAfterMidnightIsTheNewWeek() {
        LocalDate[] window = windowAt("2026-11-15T17:00:01Z", LeaderboardPeriod.WEEKLY);

        assertEquals(LocalDate.of(2026, 11, 16), window[0]);
        assertEquals(LocalDate.of(2026, 11, 22), window[1]);
    }

    @Test
    @DisplayName("Ranh giới tháng: 30/11 23:59:59 và 1/12 00:00:01")
    void monthBoundary() {
        LocalDate[] november = windowAt("2026-11-30T16:59:59Z", LeaderboardPeriod.MONTHLY);

        assertEquals(LocalDate.of(2026, 11, 1), november[0]);
        assertEquals(LocalDate.of(2026, 11, 30), november[1]);
    }

    @Test
    @DisplayName("Ranh giới năm: 31/12 23:59:59 giờ VN vẫn là ngày cuối năm")
    void yearBoundaryDaily() {
        LocalDate[] lastDay = windowAt("2026-12-31T16:59:59Z", LeaderboardPeriod.DAILY);

        assertEquals(LocalDate.of(2026, 12, 31), lastDay[0]);
        assertEquals(LocalDate.of(2026, 12, 31), lastDay[1]);
    }
}
