package com.example.english_app.service.gamification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Single entry point for awarding XP: updates the lifetime total and the per-day figure in one transaction,
 * so leaderboards over any period stay consistent with {@code student_stats.total_xp}.
 */
@Service
@RequiredArgsConstructor
public class XpLedgerService {

    private final StudentStatRepository studentStatRepository;
    private final StudentDailyActivityRepository studentDailyActivityRepository;

    @Transactional
    public void award(Long studentId, int xp) {
        studentStatRepository.addXp(studentId, xp);
        if (xp > 0) {
            studentDailyActivityRepository.addXp(
                    studentId, LocalDate.now(AppTimeZone.ZONE), xp, LocalDateTime.now(AppTimeZone.ZONE));
        }
    }
}
