package com.example.english_app.repository.classroom;

import org.springframework.data.jpa.repository.Modifying;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface AssignmentSubmissionRepository extends JpaRepository<AssignmentSubmission, Long> {
    boolean existsByAssignmentId(Long assignmentId);

    /** Whether the student already handed this result in for another assignment of the same kind. */
    boolean existsByStudentIdAndResultRefIdAndAssignmentModuleTypeAndAssignmentIdNot(
            Long studentId, Long resultRefId, ModuleType moduleType, Long assignmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AssignmentSubmission s where s.id = :id")
    Optional<AssignmentSubmission> findByIdForUpdate(@Param("id") Long id);
    
    /** Submissions of the students still ACTIVE in the course, like the statistics count them. */
    String OF_ACTIVE_STUDENTS = "FROM AssignmentSubmission s WHERE s.assignment.id = :assignmentId "
            + "AND (:status IS NULL OR s.status = :status) "
            + "AND EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course.id = s.assignment.course.id "
            + "AND cs.student.id = s.student.id "
            + "AND cs.status = com.example.english_app.entity.enums.ClassStudentStatus.ACTIVE)";

    /** {@code status} null = every status. */
    @EntityGraph(attributePaths = {"student"})
    @Query(value = "SELECT s " + OF_ACTIVE_STUDENTS, countQuery = "SELECT COUNT(s) " + OF_ACTIVE_STUDENTS)
    Page<AssignmentSubmission> findOfActiveStudents(@Param("assignmentId") Long assignmentId,
            @Param("status") AssignmentSubmissionStatus status, Pageable pageable);

    /**
     * Counts submissions per assignment and status, only for students whose enrollment has the given status;
     * {@code late}: how many of them came in after the deadline, whatever their status (a graded one stays late).
     */
    @Query("SELECT s.assignment.id AS assignmentId, s.status AS status, COUNT(s) AS total, " +
            "SUM(CASE WHEN s.assignment.deadlineAt IS NOT NULL AND s.submittedAt > s.assignment.deadlineAt " +
            "THEN 1 ELSE 0 END) AS late " +
            "FROM AssignmentSubmission s WHERE s.assignment.id IN :assignmentIds " +
            "AND EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course.id = s.assignment.course.id " +
            "AND cs.student.id = s.student.id AND cs.status = :enrollmentStatus) " +
            "GROUP BY s.assignment.id, s.status")
    List<SubmissionStatusCount> countByAssignmentIdsAndStatus(
            @Param("assignmentIds") Collection<Long> assignmentIds,
            @Param("enrollmentStatus") ClassStudentStatus enrollmentStatus);

    interface SubmissionStatusCount {
        Long getAssignmentId();

        AssignmentSubmissionStatus getStatus();

        Long getTotal();

        Long getLate();
    }

    /** The deadline changed: ungraded submissions after it become LATE, those before it SUBMITTED again. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE AssignmentSubmission s SET s.status = CASE " +
            "WHEN :deadline IS NOT NULL AND s.submittedAt > :deadline " +
            "THEN com.example.english_app.entity.enums.AssignmentSubmissionStatus.LATE " +
            "ELSE com.example.english_app.entity.enums.AssignmentSubmissionStatus.SUBMITTED END " +
            "WHERE s.assignment.id = :assignmentId AND s.status IN (" +
            "com.example.english_app.entity.enums.AssignmentSubmissionStatus.SUBMITTED, " +
            "com.example.english_app.entity.enums.AssignmentSubmissionStatus.LATE)")
    int recomputeLateness(@Param("assignmentId") Long assignmentId, @Param("deadline") LocalDateTime deadline);

    Optional<AssignmentSubmission> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    List<AssignmentSubmission> findByAssignmentId(Long assignmentId);

    /** Who submitted what, for many assignments in one query. */
    record Submitter(Long assignmentId, Long studentId) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$Submitter("
            + "s.assignment.id, s.student.id) FROM AssignmentSubmission s WHERE s.assignment.id IN :assignmentIds")
    List<Submitter> findSubmitters(@Param("assignmentIds") Collection<Long> assignmentIds);

    List<AssignmentSubmission> findAllByStudentIdAndAssignmentIdIn(Long studentId, Collection<Long> assignmentIds);

    /** A student's submissions in [from, to), with their assignment. */
    @EntityGraph(attributePaths = {"assignment"})
    List<AssignmentSubmission> findByStudentIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(
            Long studentId, LocalDateTime from, LocalDateTime to);

    /** Per student of the course: assignments submitted (any status) and the average score of the graded ones. */
    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$StudentAssignmentSummary("
            + "s.student.id, COUNT(s), AVG(CASE WHEN s.status = com.example.english_app.entity.enums.AssignmentSubmissionStatus.GRADED "
            + "THEN s.score END)) "
            + "FROM AssignmentSubmission s WHERE s.assignment.course.id = :courseId AND s.student.id IN :studentIds "
            + "GROUP BY s.student.id")
    List<StudentAssignmentSummary> summarizeStudentsInCourse(@Param("courseId") Long courseId,
            @Param("studentIds") Collection<Long> studentIds);

    record StudentAssignmentSummary(Long studentId, Long submitted, Double averageScore) {
    }

    /** Average graded score of each student enrolled in the course (one row per student with a graded submission). */
    @Query("SELECT AVG(s.score) FROM AssignmentSubmission s WHERE s.assignment.course.id = :courseId "
            + "AND s.status = com.example.english_app.entity.enums.AssignmentSubmissionStatus.GRADED AND s.score IS NOT NULL "
            + "AND s.student.id IN (SELECT cs.student.id FROM CourseStudent cs WHERE cs.course.id = :courseId) "
            + "GROUP BY s.student.id")
    List<Double> averageScoresOfStudentsInCourse(@Param("courseId") Long courseId);

    // Học sinh xem lịch sử làm bài của mình trong khoá học
    Page<AssignmentSubmission> findAllByStudentId(Long studentId, Pageable pageable);
}
