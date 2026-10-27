package com.example.english_app.util;

import java.time.LocalDate;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.gamification.StudentStat;

public final class StreakCalculator {

    private StreakCalculator() {
    }

    public static int activeStreak(StudentStat stat) {
        return activeStreak(stat, LocalDate.now(AppTimeZone.ZONE));
    }

    public static int activeStreak(StudentStat stat, LocalDate today) {
        if (stat == null || stat.getLastActivityDate() == null || stat.getCurrentStreak() == null || today == null) {
            return 0;
        }
        return stat.getLastActivityDate().isBefore(today.minusDays(1)) ? 0 : stat.getCurrentStreak();
    }

    public static short activeStreakShort(StudentStat stat) {
        return (short) activeStreak(stat);
    }

    public static short activeStreakShort(StudentStat stat, LocalDate today) {
        return (short) activeStreak(stat, today);
    }
}
