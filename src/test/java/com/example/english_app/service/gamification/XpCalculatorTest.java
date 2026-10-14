package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.gamification.StudentStat;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class XpCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 15);

    @Test
    void correctAnswerEarnsTheGameTypeBaseXp() {
        assertThat(XpCalculator.answerXp(GameType.MATCHING_FLASH, 10, true)).isEqualTo((short) 10);
        assertThat(XpCalculator.answerXp(GameType.LISTEN_CHOOSE, 10, true)).isEqualTo((short) 10);
        assertThat(XpCalculator.answerXp(GameType.WORD_SCRAMBLE, 10, true)).isEqualTo((short) 15);
        assertThat(XpCalculator.answerXp(GameType.FILL_CONTEXT, 10, true)).isEqualTo((short) 20);
    }

    @Test
    void answeringWithinThreeSecondsAddsTheSpeedBonus() {
        assertThat(XpCalculator.answerXp(GameType.FILL_CONTEXT, 3, true)).isEqualTo((short) 25);
        assertThat(XpCalculator.answerXp(GameType.FILL_CONTEXT, 4, true)).isEqualTo((short) 20);
    }

    @Test
    void wrongAnswerEarnsNothingEvenWhenFast() {
        assertThat(XpCalculator.answerXp(GameType.WORD_SCRAMBLE, 1, false)).isZero();
    }

    @Test
    void firstEverActivityStartsTheStreak() {
        StudentStat stat = StudentStat.builder().build();

        XpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 1);
        assertThat(stat.getLongestStreak()).isEqualTo((short) 1);
        assertThat(stat.getLastActivityDate()).isEqualTo(TODAY);
    }

    @Test
    void studyingTheNextDayExtendsTheStreakAndTheRecord() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 4).longestStreak((short) 4)
                .lastActivityDate(TODAY.minusDays(1)).build();

        XpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 5);
        assertThat(stat.getLongestStreak()).isEqualTo((short) 5);
    }

    @Test
    void secondActivityOfTheDayKeepsTheStreak() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 4).longestStreak((short) 9)
                .lastActivityDate(TODAY).build();

        XpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 4);
    }

    @Test
    void missedDayRestartsTheStreakButKeepsTheRecord() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 4).longestStreak((short) 9)
                .lastActivityDate(TODAY.minusDays(3)).build();

        XpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 1);
        assertThat(stat.getLongestStreak()).isEqualTo((short) 9);
    }
}
