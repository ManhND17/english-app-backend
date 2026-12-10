package com.example.english_app.repository.onboarding;

import com.example.english_app.entity.onboarding.StudentOnboarding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface OnboardingRepository extends JpaRepository<StudentOnboarding, Long> {

    Optional<StudentOnboarding> findByStudentId(Long studentId);

    @Query("SELECT ob FROM StudentOnboarding ob JOIN FETCH ob.student WHERE ob.student.id = :userId")
    Optional<StudentOnboarding> findByStudentIdWithUser(@Param("userId") Long userId);

    boolean existsByStudentId(Long studentId);

    /**
     * Learners with a roadmap whose reminder time falls in [from, to) (or who set none, when useDefault) and who
     * have not studied on {@code today}.
     */
    @Query("SELECT ob FROM StudentOnboarding ob JOIN FETCH ob.student s " +
           "WHERE ob.roadmapJson IS NOT NULL " +
           "AND ((ob.reminderTime IS NULL AND :useDefault = true) " +
           "OR (ob.reminderTime >= :from AND ob.reminderTime < :to)) " +
           "AND NOT EXISTS (SELECT 1 FROM StudentDailyActivity a WHERE a.studentId = s.id " +
           "AND a.activityDate = :today AND a.activityCount > 0)")
    List<StudentOnboarding> findRoadmapReminders(
            @Param("from") LocalTime from,
            @Param("to") LocalTime to,
            @Param("useDefault") boolean useDefault,
            @Param("today") LocalDate today);
}
