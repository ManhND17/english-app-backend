package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.gamification.StudentStat;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

import static com.example.english_app.constant.MinigameConstants.*;

/** XP of a mini-game answer and the daily streak that answers keep alive. */
@Component
public class XpCalculator {

    /** Correct answers earn the game type's base XP plus the speed bonus; wrong answers earn nothing. */
    public short answerXp(GameType type, int durationSeconds, boolean correct) {
        if (!correct) {
            return 0;
        }
        int xp = switch (type) {
            case MATCHING_FLASH -> XP_MATCHING_FLASH;
            case LISTEN_CHOOSE -> XP_LISTEN_CHOOSE;
            case WORD_SCRAMBLE -> XP_WORD_SCRAMBLE;
            case FILL_CONTEXT -> XP_FILL_CONTEXT;
        };
        if (durationSeconds <= FAST_ANSWER_SECONDS) {
            xp += SPEED_BONUS_XP;
        }
        return (short) xp;
    }

    /** First activity of a day: +1 after studying yesterday, back to 1 after a missed day; keeps the longest streak. */
    public void updateStreak(StudentStat stat, LocalDate today) {
        LocalDate lastDate = stat.getLastActivityDate();
        if (lastDate == null) {
            stat.setCurrentStreak((short) 1);
        } else if (lastDate.equals(today.minusDays(1))) {
            stat.setCurrentStreak((short) (stat.getCurrentStreak() + 1));
        } else if (!lastDate.equals(today)) {
            stat.setCurrentStreak((short) 1);
        }
        stat.setLastActivityDate(today);
        if (stat.getCurrentStreak() > stat.getLongestStreak()) {
            stat.setLongestStreak(stat.getCurrentStreak());
        }
    }
}
