package com.example.english_app.service.gamification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@DisplayName("XpLedgerService Unit Tests")
class XpLedgerServiceTest {

    private final StudentStatRepository statRepository = mock(StudentStatRepository.class);
    private final StudentDailyActivityRepository dailyRepository = mock(StudentDailyActivityRepository.class);
    private final XpLedgerService ledger = new XpLedgerService(statRepository, dailyRepository);

    @Test
    @DisplayName("Cộng XP vào tổng và vào ngày hiện tại theo múi giờ nghiệp vụ")
    void award_updatesLifetimeTotalAndTodaysFigure() {
        ledger.award(5L, 12);

        verify(statRepository).addXp(5L, 12);
        verify(dailyRepository).addXp(eq(5L), eq(LocalDate.now(AppTimeZone.ZONE)), eq(12), any());
    }

    @Test
    @DisplayName("0 XP vẫn tạo dòng student_stats nhưng không tạo dòng hoạt động ngày")
    void award_zeroXpSkipsDailyRow() {
        ledger.award(5L, 0);

        verify(statRepository).addXp(5L, 0);
        verify(dailyRepository, never()).addXp(anyLong(), any(), anyInt(), any());
    }
}
