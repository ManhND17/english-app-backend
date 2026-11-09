package com.example.english_app.service.leaderboard;

import com.example.english_app.dto.response.leaderboard.AdminLeaderboardPageResponse;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore.RankedStudent;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("AdminLeaderboardService Unit Tests")
class AdminLeaderboardServiceTest {

    private final AdminLeaderboardStore store = mock(AdminLeaderboardStore.class);
    private final LeaderboardJobRunStore jobRunStore = mock(LeaderboardJobRunStore.class);
    private final LeaderboardNotificationService notificationService = mock(LeaderboardNotificationService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TaskExecutor directExecutor = Runnable::run;
    private static final java.time.Clock CLOCK = java.time.Clock.fixed(java.time.Instant.parse("2026-11-11T03:00:00Z"), com.example.english_app.config.AppTimeZone.ZONE);

    private AdminLeaderboardService service(boolean notificationEnabled) {
        return new AdminLeaderboardService(store, jobRunStore, notificationService, userRepository, directExecutor,
                CLOCK, notificationEnabled);
    }

    private static RankedStudent student(long id, String name, int rank, long score, long total, long matched) {
        return new RankedStudent(id, name, id + "@x.com", null, score, rank, total, matched);
    }

    @Test
    @DisplayName("Trang kết quả mang theo tổng người tham gia và số dòng khớp tìm kiếm; size và page bị chặn")
    void page_clampsAndReportsTotals() {
        when(store.page(eq("XP"), any(), any(), eq("an"), eq(100), eq(0)))
                .thenReturn(List.of(student(1, "An", 5, 90, 300, 12)));

        AdminLeaderboardPageResponse page = service(true).page(
                LeaderboardMetric.XP, LeaderboardPeriod.WEEKLY, "  an  ", -3, 5000);

        assertEquals(300, page.totalParticipants());
        assertEquals(12, page.matched());
        assertEquals(0, page.page());
        assertEquals(100, page.size());
        assertEquals(5, page.entries().getFirst().rank());
    }

    @Test
    @DisplayName("Không có kết quả: tổng bằng 0")
    void page_emptyResult() {
        when(store.page(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of());

        AdminLeaderboardPageResponse page = service(true).page(LeaderboardMetric.XP, LeaderboardPeriod.DAILY, null, 0, 20);

        assertEquals(0, page.totalParticipants());
        assertTrue(page.entries().isEmpty());
    }

    @Test
    @DisplayName("CSV có BOM, tiêu đề theo metric và vô hiệu hóa công thức trong tên")
    void exportCsv_neutralisesFormulasAndQuotesNames() {
        when(store.page(eq("STUDY_TIME"), any(), any(), eq(""), eq(AdminLeaderboardService.MAX_EXPORT_ROWS), eq(0)))
                .thenReturn(List.of(student(1, "=HYPERLINK(\"x\")", 1, 120, 2, 2), student(2, "Le, Van \"B\"", 2, 60, 2, 2)));

        String csv = service(true).exportCsv(LeaderboardMetric.STUDY_TIME, LeaderboardPeriod.WEEKLY);

        String[] lines = csv.split("\r\n");
        assertTrue(lines[0].startsWith("﻿"));
        assertEquals("Hạng,Họ tên,Email,Phút học", lines[0].substring(1));
        assertEquals("1,\"'=HYPERLINK(\"\"x\"\")\",\"1@x.com\",120", lines[1]);
        assertEquals("2,\"Le, Van \"\"B\"\"\",\"2@x.com\",60", lines[2]);
    }

    @Test
    @DisplayName("Chỉ học viên mới bị loại khỏi bảng xếp hạng; người dùng không tồn tại báo lỗi")
    void exclude_validatesTarget() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.TEACHER).build()));
        when(userRepository.findById(8L)).thenReturn(Optional.of(User.builder().id(8L).role(Role.STUDENT).build()));

        AppException notStudent = assertThrows(AppException.class, () -> service(true).exclude(1L, 7L, "x"));
        assertEquals(ErrorCode.LEADERBOARD_USER_NOT_RANKABLE, notStudent.getErrorCode());
        AppException missing = assertThrows(AppException.class, () -> service(true).exclude(1L, 99L, "x"));
        assertEquals(ErrorCode.USER_NOT_FOUND, missing.getErrorCode());

        service(true).exclude(1L, 8L, "  gian lận XP  ");
        verify(store).exclude(8L, "gian lận XP", 1L);
    }

    @Test
    @DisplayName("Chạy lại thật khi thông báo bị tắt bị từ chối, dry-run vẫn được")
    void rerun_respectsFeatureFlag() {
        AppException disabled = assertThrows(AppException.class, () -> service(false).rerunToday(false, 1L));
        assertEquals(ErrorCode.LEADERBOARD_NOTIFICATION_DISABLED, disabled.getErrorCode());
        verifyNoInteractions(notificationService);

        service(false).rerunToday(true, 1L);
        verify(notificationService).runDaily(any(), eq(true));
    }

    @Test
    @DisplayName("Không chạy lại khi job hôm nay đang chạy")
    void rerun_rejectedWhileRunning() {
        when(jobRunStore.isRunning(eq(LeaderboardNotificationService.JOB_TYPE), any(), any())).thenReturn(true);

        AppException running = assertThrows(AppException.class, () -> service(true).rerunToday(false, 1L));

        assertEquals(ErrorCode.LEADERBOARD_JOB_RUNNING, running.getErrorCode());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("Chạy lại hợp lệ gọi job cho ngày hôm nay")
    void rerun_runsToday() {
        service(true).rerunToday(false, 1L);

        verify(notificationService).runDaily(any(), eq(false));
    }
}
