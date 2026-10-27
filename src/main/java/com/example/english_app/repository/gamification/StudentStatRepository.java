package com.example.english_app.repository.gamification;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.example.english_app.entity.gamification.StudentStat;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface StudentStatRepository extends JpaRepository<StudentStat, Long> {
    Optional<StudentStat> findByStudentId(Long studentId);

    List<StudentStat> findByStudentIdIn(java.util.Collection<Long> studentIds);

    /** Streaks that end tonight: studied yesterday, nothing recorded today, account usable. */
    @Query("SELECT s FROM StudentStat s JOIN FETCH s.student u WHERE s.currentStreak >= :minStreak "
            + "AND s.lastActivityDate = :yesterday AND u.isActive = true AND u.deletedAt IS NULL "
            + "AND NOT EXISTS (SELECT 1 FROM StudentDailyActivity d WHERE d.studentId = u.id AND d.activityDate = :today)")
    List<StudentStat> findStreaksAtRisk(@Param("minStreak") short minStreak, @Param("yesterday") LocalDate yesterday,
                                        @Param("today") LocalDate today);

    /**
     * Adds XP in one statement (creates the row on first use), so two concurrent rewards never overwrite each other,
     * unlike reading the entity, adding and saving it back.
     */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into student_stats(student_id, total_xp, current_streak, longest_streak,
                streak_freeze_count, total_study_minutes, updated_at)
            values (:studentId,:xp,0,0,0,0,CURRENT_TIMESTAMP)
            on conflict (student_id) do update set
                total_xp = student_stats.total_xp + EXCLUDED.total_xp, updated_at = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    void addXp(@Param("studentId") Long studentId, @Param("xp") int xp);

    @Transactional
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into student_stats(student_id, total_xp, current_streak, longest_streak,
                streak_freeze_count, total_study_minutes, last_activity_date, updated_at)
            values (:studentId, 0, 1, 1, 0, 0, :today, CURRENT_TIMESTAMP)
            on conflict (student_id) do update set
                current_streak = case
                    when student_stats.last_activity_date >= :today then student_stats.current_streak
                    when student_stats.last_activity_date = CAST(:today AS date) - 1 then student_stats.current_streak + 1
                    else 1 end,
                longest_streak = greatest(student_stats.longest_streak, case
                    when student_stats.last_activity_date >= :today then student_stats.current_streak
                    when student_stats.last_activity_date = CAST(:today AS date) - 1 then student_stats.current_streak + 1
                    else 1 end),
                last_activity_date = greatest(student_stats.last_activity_date, :today),
                updated_at = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    int recordActivityDay(@Param("studentId") Long studentId, @Param("today") LocalDate today);
}
