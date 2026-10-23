package com.example.english_app.repository.gamification;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.example.english_app.entity.gamification.StudentStat;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface StudentStatRepository extends JpaRepository<StudentStat, Long> {
    Optional<StudentStat> findByStudentId(Long studentId);

    /** Streaks that end tonight: studied yesterday, nothing recorded today, account usable. */
    @Query("SELECT s FROM StudentStat s JOIN FETCH s.student u WHERE s.currentStreak >= :minStreak "
            + "AND s.lastActivityDate = :yesterday AND u.isActive = true AND u.deletedAt IS NULL "
            + "AND NOT EXISTS (SELECT 1 FROM StudentDailyActivity d WHERE d.studentId = u.id AND d.activityDate = :today)")
    List<StudentStat> findStreaksAtRisk(@Param("minStreak") short minStreak, @Param("yesterday") LocalDate yesterday,
                                        @Param("today") LocalDate today);
}

