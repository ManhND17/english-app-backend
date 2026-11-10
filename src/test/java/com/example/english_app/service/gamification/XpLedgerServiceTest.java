package com.example.english_app.service.gamification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private XpLedgerService ledgerAt(String utcInstant) {
        return new XpLedgerService(statRepository, dailyRepository,
                Clock.fixed(Instant.parse(utcInstant), AppTimeZone.ZONE));
    }

    private LocalDate awardedDate(XpLedgerService ledger) {
        ledger.award(5L, 12);
        ArgumentCaptor<LocalDate> date = ArgumentCaptor.forClass(LocalDate.class);
        verify(dailyRepository).addXp(eq(5L), date.capture(), eq(12), any());
        return date.getValue();
    }

    @Test
    @DisplayName("Cộng XP vào tổng và vào ngày hiện tại")
    void award_updatesLifetimeTotalAndTodaysFigure() {
        // 03:00 UTC is 10:00 in Ho Chi Minh, same calendar day
        XpLedgerService ledger = ledgerAt("2026-11-09T03:00:00Z");

        ledger.award(5L, 12);

        verify(statRepository).addXp(5L, 12);
        verify(dailyRepository).addXp(eq(5L), eq(LocalDate.of(2026, 11, 9)), eq(12), any());
    }

    @Test
    @DisplayName("23:59:59 giờ Việt Nam vẫn tính cho ngày đó dù đã sang ngày mới theo UTC không")
    void award_justBeforeMidnightInVietnamCountsForThatDay() {
        // 16:59:59 UTC is 23:59:59 on 9 Nov in Ho Chi Minh
        assertEquals(LocalDate.of(2026, 11, 9), awardedDate(ledgerAt("2026-11-09T16:59:59Z")));
    }

    @Test
    @DisplayName("00:00:01 giờ Việt Nam tính cho ngày mới, dù UTC vẫn là ngày hôm trước")
    void award_justAfterMidnightInVietnamCountsForTheNextDay() {
        // 17:00:01 UTC on 9 Nov is already 00:00:01 on 10 Nov in Ho Chi Minh
        assertEquals(LocalDate.of(2026, 11, 10), awardedDate(ledgerAt("2026-11-09T17:00:01Z")));
    }

    @Test
    @DisplayName("Thời điểm ghi nhận là giờ địa phương Việt Nam, không phải UTC")
    void award_recordsWallClockTimeInBusinessZone() {
        XpLedgerService ledger = ledgerAt("2026-11-09T16:59:59Z");

        ledger.award(5L, 12);

        ArgumentCaptor<LocalDateTime> at = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(dailyRepository).addXp(eq(5L), any(), eq(12), at.capture());
        assertEquals(LocalDateTime.of(2026, 11, 9, 23, 59, 59), at.getValue());
    }

    @Test
    @DisplayName("0 XP vẫn tạo dòng student_stats nhưng không tạo dòng hoạt động ngày")
    void award_zeroXpSkipsDailyRow() {
        ledgerAt("2026-11-09T03:00:00Z").award(5L, 0);

        verify(statRepository).addXp(5L, 0);
        verify(dailyRepository, never()).addXp(anyLong(), any(), anyInt(), any());
    }
}
