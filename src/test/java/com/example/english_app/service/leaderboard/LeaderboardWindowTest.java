package com.example.english_app.service.leaderboard;

import com.example.english_app.entity.enums.LeaderboardPeriod;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("LeaderboardWindow Unit Tests")
class LeaderboardWindowTest {

    @Test
    @DisplayName("Tuần bắt đầu từ thứ Hai và reset vào 00:00 thứ Hai tuần sau")
    void weekly_midWeekStartsOnMonday() {
        // 2026-11-11 is a Wednesday
        LeaderboardWindow window = LeaderboardWindow.of(LeaderboardPeriod.WEEKLY, LocalDate.of(2026, 11, 11));

        assertEquals(LocalDate.of(2026, 11, 9), window.start());
        assertEquals(LocalDate.of(2026, 11, 15), window.end());
        assertEquals(LocalDateTime.of(2026, 11, 16, 0, 0), window.resetsAt());
    }

    @Test
    @DisplayName("Chủ nhật vẫn thuộc tuần bắt đầu từ thứ Hai trước đó")
    void weekly_sundayBelongsToPreviousMonday() {
        LeaderboardWindow window = LeaderboardWindow.of(LeaderboardPeriod.WEEKLY, LocalDate.of(2026, 11, 15));

        assertEquals(LocalDate.of(2026, 11, 9), window.start());
    }

    @Test
    @DisplayName("Tháng 2 năm nhuận kết thúc ngày 29")
    void monthly_handlesLeapFebruary() {
        LeaderboardWindow window = LeaderboardWindow.of(LeaderboardPeriod.MONTHLY, LocalDate.of(2028, 2, 10));

        assertEquals(LocalDate.of(2028, 2, 1), window.start());
        assertEquals(LocalDate.of(2028, 2, 29), window.end());
        assertEquals(LocalDateTime.of(2028, 3, 1, 0, 0), window.resetsAt());
    }

    @Test
    @DisplayName("Ngày reset vào nửa đêm kế tiếp; ALL_TIME không reset")
    void daily_andAllTime() {
        LocalDate today = LocalDate.of(2026, 12, 31);

        assertEquals(LocalDateTime.of(2027, 1, 1, 0, 0), LeaderboardWindow.of(LeaderboardPeriod.DAILY, today).resetsAt());
        assertNull(LeaderboardWindow.of(LeaderboardPeriod.ALL_TIME, today).resetsAt());
    }
}
