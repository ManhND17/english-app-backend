package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.StudentDailyActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

public interface StudentDailyActivityRepository extends JpaRepository<StudentDailyActivity, Long> {

    Optional<StudentDailyActivity> findByStudentIdAndActivityDate(Long studentId, LocalDate activityDate);

    java.util.List<StudentDailyActivity> findByStudentIdAndActivityDateBetween(
            Long studentId, LocalDate from, LocalDate to);

    @Modifying
    @Query(value = """
            INSERT INTO student_daily_activity (
                student_id, activity_date, measured_seconds,
                estimated_seconds, activity_count, updated_at)
            VALUES (
                :studentId, :activityDate, :measuredSeconds,
                :estimatedSeconds, 1, :updatedAt)
            ON CONFLICT (student_id, activity_date)
            DO UPDATE SET
                measured_seconds = student_daily_activity.measured_seconds + EXCLUDED.measured_seconds,
                estimated_seconds = student_daily_activity.estimated_seconds + EXCLUDED.estimated_seconds,
                activity_count = student_daily_activity.activity_count + 1,
                updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    int accumulate(
            @Param("studentId") Long studentId,
            @Param("activityDate") LocalDate activityDate,
            @Param("measuredSeconds") int measuredSeconds,
            @Param("estimatedSeconds") int estimatedSeconds,
            @Param("updatedAt") LocalDateTime updatedAt);

    /** XP-only upsert: leaves activity_count untouched so an XP award alone never counts as a study session. */
    @Modifying
    @Query(value = """
            INSERT INTO student_daily_activity (
                student_id, activity_date, measured_seconds,
                estimated_seconds, activity_count, xp_earned, updated_at)
            VALUES (:studentId, :activityDate, 0, 0, 0, :xp, :updatedAt)
            ON CONFLICT (student_id, activity_date)
            DO UPDATE SET
                xp_earned = student_daily_activity.xp_earned + EXCLUDED.xp_earned,
                updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    int addXp(
            @Param("studentId") Long studentId,
            @Param("activityDate") LocalDate activityDate,
            @Param("xp") int xp,
            @Param("updatedAt") LocalDateTime updatedAt);

    @Query("SELECT COALESCE(SUM(s.measuredSeconds + s.estimatedSeconds), 0L) / 60 FROM StudentDailyActivity s WHERE s.studentId = :studentId")
    Long sumTotalStudyMinutesByStudentId(@Param("studentId") Long studentId);

    @Query("""
            SELECT s.studentId AS studentId, (COALESCE(SUM(s.measuredSeconds + s.estimatedSeconds), 0L) / 60) AS totalStudyMinutes
            FROM StudentDailyActivity s
            WHERE s.studentId IN :studentIds
            GROUP BY s.studentId
            """)
    java.util.List<StudentStudyMinutesProjection> sumTotalStudyMinutesByStudentIdIn(@Param("studentIds") java.util.Collection<Long> studentIds);

    /**
     * XP and study minutes per student of a course within [from, to], ignoring days before the student joined:
     * a latecomer is not credited with what they did before the course.
     */
    @Query(value = """
            SELECT d.student_id AS "studentId",
                   COALESCE(SUM(d.xp_earned), 0) AS "xp",
                   COALESCE(SUM(d.measured_seconds + d.estimated_seconds), 0) / 60 AS "studyMinutes"
            FROM student_daily_activity d
            JOIN course_students cs ON cs.student_id = d.student_id AND cs.course_id = :courseId
            WHERE d.activity_date BETWEEN :from AND :to
              AND d.activity_date >= CAST(cs.joined_at AS date)
            GROUP BY d.student_id
            """, nativeQuery = true)
    java.util.List<CourseActivityTotals> sumCourseActivity(
            @Param("courseId") Long courseId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    interface CourseActivityTotals {
        Long getStudentId();
        Long getXp();
        Long getStudyMinutes();
    }

    interface StudentStudyMinutesProjection {
        Long getStudentId();
        Long getTotalStudyMinutes();
    }

    /** Study minutes, days with activity and activities between two dates, inclusive (end-of-roadmap report). */
    @Query("""
            SELECT COALESCE(SUM(s.measuredSeconds + s.estimatedSeconds), 0L) / 60 AS studyMinutes,
                   COUNT(CASE WHEN s.activityCount > 0 THEN 1 END) AS activeDays,
                   COALESCE(SUM(s.activityCount), 0L) AS activities
            FROM StudentDailyActivity s
            WHERE s.studentId = :studentId AND s.activityDate >= :from AND s.activityDate <= :to
            """)
    StudyOverview summarizeBetween(
            @Param("studentId") Long studentId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    interface StudyOverview {
        Long getStudyMinutes();

        Long getActiveDays();

        Long getActivities();
    }

    /** Daily rows of several students in [from, to]. */
    java.util.List<StudentDailyActivity> findByStudentIdInAndActivityDateBetween(
            java.util.Collection<Long> studentIds, LocalDate from, LocalDate to);

    /** The last day each student did anything. */
    record LastActiveDay(Long studentId, LocalDate day) {
    }

    @Query("SELECT new com.example.english_app.repository.adaptive.StudentDailyActivityRepository$LastActiveDay("
            + "s.studentId, MAX(s.activityDate)) FROM StudentDailyActivity s "
            + "WHERE s.studentId IN :studentIds AND s.activityCount > 0 GROUP BY s.studentId")
    java.util.List<LastActiveDay> findLastActiveDays(@Param("studentIds") java.util.Collection<Long> studentIds);
}
