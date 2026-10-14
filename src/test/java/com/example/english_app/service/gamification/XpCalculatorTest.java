package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.gamification.StudentStat;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class XpCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 15);

    private final XpCalculator xpCalculator = new XpCalculator();

    @Test
    void correctAnswerEarnsTheGameTypeBaseXp() {
        assertThat(xpCalculator.answerXp(GameType.MATCHING_FLASH, 10, true)).isEqualTo((short) 10);
        assertThat(xpCalculator.answerXp(GameType.LISTEN_CHOOSE, 10, true)).isEqualTo((short) 10);
        assertThat(xpCalculator.answerXp(GameType.WORD_SCRAMBLE, 10, true)).isEqualTo((short) 15);
        assertThat(xpCalculator.answerXp(GameType.FILL_CONTEXT, 10, true)).isEqualTo((short) 20);
    }

    @Test
    void answeringWithinThreeSecondsAddsTheSpeedBonus() {
        assertThat(xpCalculator.answerXp(GameType.FILL_CONTEXT, 3, true)).isEqualTo((short) 25);
        assertThat(xpCalculator.answerXp(GameType.FILL_CONTEXT, 4, true)).isEqualTo((short) 20);
    }

    @Test
    void wrongAnswerEarnsNothingEvenWhenFast() {
        assertThat(xpCalculator.answerXp(GameType.WORD_SCRAMBLE, 1, false)).isZero();
    }

    @Test
    void firstEverActivityStartsTheStreak() {
        StudentStat stat = StudentStat.builder().build();

        xpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 1);
        assertThat(stat.getLongestStreak()).isEqualTo((short) 1);
        assertThat(stat.getLastActivityDate()).isEqualTo(TODAY);
    }

    @Test
    void studyingTheNextDayExtendsTheStreakAndTheRecord() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 4).longestStreak((short) 4)
                .lastActivityDate(TODAY.minusDays(1)).build();

        xpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 5);
        assertThat(stat.getLongestStreak()).isEqualTo((short) 5);
    }

    @Test
    void secondActivityOfTheDayKeepsTheStreak() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 4).longestStreak((short) 9)
                .lastActivityDate(TODAY).build();

        xpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 4);
    }

    @Test
    void missedDayRestartsTheStreakButKeepsTheRecord() {
        StudentStat stat = StudentStat.builder().currentStreak((short) 4).longestStreak((short) 9)
                .lastActivityDate(TODAY.minusDays(3)).build();

        xpCalculator.updateStreak(stat, TODAY);

        assertThat(stat.getCurrentStreak()).isEqualTo((short) 1);
        assertThat(stat.getLongestStreak()).isEqualTo((short) 9);
    }
}
