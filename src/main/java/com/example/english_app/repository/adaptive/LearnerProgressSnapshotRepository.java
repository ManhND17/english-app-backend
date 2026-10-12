package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LearnerProgressSnapshotRepository extends JpaRepository<LearnerProgressSnapshot, Long> {

    Optional<LearnerProgressSnapshot> findByStudentIdAndSnapshotDate(Long studentId, LocalDate snapshotDate);

    List<LearnerProgressSnapshot> findByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
            Long studentId, LocalDate from, LocalDate to);

    /** Latest snapshot on or before a day: the values a chart shows for a day without study. */
    Optional<LearnerProgressSnapshot> findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
            Long studentId, LocalDate date);

    /** Earliest snapshot in a window: the comparison point of a learner who started less than a week ago. */
    Optional<LearnerProgressSnapshot> findFirstByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
            Long studentId, LocalDate from, LocalDate to);

    /** Students who studied on a day but have no snapshot for it, e.g. because an event failed. */
    @Query("""
            SELECT a.studentId FROM StudentDailyActivity a
            WHERE a.activityDate = :date
              AND NOT EXISTS (SELECT 1 FROM LearnerProgressSnapshot s
                              WHERE s.studentId = a.studentId AND s.snapshotDate = :date)
            ORDER BY a.studentId
            """)
    List<Long> findStudentsMissingSnapshot(@Param("date") LocalDate date);
}
