package com.example.english_app.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.example.english_app.entity.gamification.StudentStat;

class StreakCalculatorTest {

    private final LocalDate today = LocalDate.of(2026, 10, 27);

    @Test
    void activeStreak_returnsZeroWhenStatIsNull() {
        assertThat(StreakCalculator.activeStreak(null, today)).isEqualTo(0);
        assertThat(StreakCalculator.activeStreakShort(null, today)).isEqualTo((short) 0);
    }

    @Test
    void activeStreak_returnsZeroWhenLastActivityDateIsNull() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 5).lastActivityDate(null).build();
        assertThat(StreakCalculator.activeStreak(stat, today)).isEqualTo(0);
        assertThat(StreakCalculator.activeStreakShort(stat, today)).isEqualTo((short) 0);
    }

    @Test
    void activeStreak_returnsZeroWhenCurrentStreakIsNull() {
        StudentStat stat = StudentStat.builder().currentStreak(null).lastActivityDate(today).build();
        assertThat(StreakCalculator.activeStreak(stat, today)).isEqualTo(0);
        assertThat(StreakCalculator.activeStreakShort(stat, today)).isEqualTo((short) 0);
    }

    @Test
    void activeStreak_returnsZeroWhenTodayIsNull() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 5).lastActivityDate(today).build();
        assertThat(StreakCalculator.activeStreak(stat, null)).isEqualTo(0);
        assertThat(StreakCalculator.activeStreakShort(stat, null)).isEqualTo((short) 0);
    }

    @Test
    void activeStreak_returnsCurrentStreakWhenStudiedToday() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 7).lastActivityDate(today).build();
        assertThat(StreakCalculator.activeStreak(stat, today)).isEqualTo(7);
        assertThat(StreakCalculator.activeStreakShort(stat, today)).isEqualTo((short) 7);
    }

    @Test
    void activeStreak_returnsCurrentStreakWhenStudiedYesterday() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 7).lastActivityDate(today.minusDays(1)).build();
        assertThat(StreakCalculator.activeStreak(stat, today)).isEqualTo(7);
        assertThat(StreakCalculator.activeStreakShort(stat, today)).isEqualTo((short) 7);
    }

    @Test
    void activeStreak_returnsZeroWhenStudiedTwoDaysAgo() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 7).lastActivityDate(today.minusDays(2)).build();
        assertThat(StreakCalculator.activeStreak(stat, today)).isEqualTo(0);
        assertThat(StreakCalculator.activeStreakShort(stat, today)).isEqualTo((short) 0);
    }

    @Test
    void activeStreak_returnsZeroWhenStudiedManyDaysAgo() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 15).lastActivityDate(today.minusDays(10)).build();
        assertThat(StreakCalculator.activeStreak(stat, today)).isEqualTo(0);
        assertThat(StreakCalculator.activeStreakShort(stat, today)).isEqualTo((short) 0);
    }
}
