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

    List<AssignmentSubmission> findByAssignmentCourseIdAndStudentId(Long courseId, Long studentId);

    List<AssignmentSubmission> findByAssignmentId(Long assignmentId);

    List<AssignmentSubmission> findByAssignmentIdIn(Collection<Long> assignmentIds);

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

    // ---- Teacher dashboard (TeacherDashboardService); all over the courses of one teacher ----

    @Query("SELECT s.submittedAt FROM AssignmentSubmission s "
            + "WHERE s.assignment.course.id IN :courseIds AND s.submittedAt >= :from")
    List<LocalDateTime> findSubmittedTimes(@Param("courseIds") Collection<Long> courseIds, @Param("from") LocalDateTime from);

    @Query("SELECT s.gradedAt FROM AssignmentSubmission s "
            + "WHERE s.assignment.course.id IN :courseIds AND s.gradedAt >= :from")
    List<LocalDateTime> findGradedTimes(@Param("courseIds") Collection<Long> courseIds, @Param("from") LocalDateTime from);

    /** One graded score: who, in which course, for which kind of assignment, when. */
    record GradedScore(Long studentId, Long courseId, com.example.english_app.entity.enums.ModuleType moduleType,
            java.math.BigDecimal score, LocalDateTime gradedAt) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$GradedScore("
            + "s.student.id, s.assignment.course.id, s.assignment.moduleType, s.score, s.gradedAt) "
            + "FROM AssignmentSubmission s WHERE s.assignment.course.id IN :courseIds "
            + "AND s.status = com.example.english_app.entity.enums.AssignmentSubmissionStatus.GRADED "
            + "AND s.score IS NOT NULL AND s.gradedAt >= :from")
    List<GradedScore> findGradedScores(@Param("courseIds") Collection<Long> courseIds, @Param("from") LocalDateTime from);

    /** A submission made after its deadline. */
    record LateSubmission(Long studentId, Long courseId) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$LateSubmission("
            + "s.student.id, s.assignment.course.id) FROM AssignmentSubmission s "
            + "WHERE s.assignment.course.id IN :courseIds AND s.assignment.deadlineAt IS NOT NULL "
            + "AND s.submittedAt > s.assignment.deadlineAt AND s.submittedAt >= :from")
    List<LateSubmission> findLateSubmissions(@Param("courseIds") Collection<Long> courseIds, @Param("from") LocalDateTime from);

    /** A submission event for the activity feed. */
    record SubmissionEvent(String studentName, Long courseId, String courseName, String assignmentTitle,
            LocalDateTime occurredAt) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$SubmissionEvent("
            + "s.student.fullName, s.assignment.course.id, s.assignment.course.name, s.assignment.title, s.submittedAt) "
            + "FROM AssignmentSubmission s WHERE s.assignment.course.id IN :courseIds AND s.submittedAt IS NOT NULL "
            + "ORDER BY s.submittedAt DESC")
    List<SubmissionEvent> findRecentSubmitted(@Param("courseIds") Collection<Long> courseIds, Pageable pageable);

    /** Gradings by the teacher (auto-graded answers are already in the feed as submissions). */
    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$SubmissionEvent("
            + "s.student.fullName, s.assignment.course.id, s.assignment.course.name, s.assignment.title, s.commentedAt) "
            + "FROM AssignmentSubmission s WHERE s.assignment.course.id IN :courseIds AND s.commentedAt IS NOT NULL "
            + "ORDER BY s.commentedAt DESC")
    List<SubmissionEvent> findRecentTeacherGraded(@Param("courseIds") Collection<Long> courseIds, Pageable pageable);

    /** Ungraded submissions (SUBMITTED, LATE) of students still active in their course, counted per status. */
    record StatusCount(AssignmentSubmissionStatus status, Long total) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$StatusCount("
            + "s.status, COUNT(s)) FROM AssignmentSubmission s WHERE s.assignment.course.id IN :courseIds "
            + "AND s.status IN (com.example.english_app.entity.enums.AssignmentSubmissionStatus.SUBMITTED, "
            + "com.example.english_app.entity.enums.AssignmentSubmissionStatus.LATE) "
            + "AND EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course.id = s.assignment.course.id "
            + "AND cs.student.id = s.student.id AND cs.status = com.example.english_app.entity.enums.ClassStudentStatus.ACTIVE) "
            + "GROUP BY s.status")
    List<StatusCount> countUngradedByStatus(@Param("courseIds") Collection<Long> courseIds);

    /** When each student submitted each of some assignments. */
    record SubmissionTime(Long assignmentId, Long studentId, LocalDateTime submittedAt) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.AssignmentSubmissionRepository$SubmissionTime("
            + "s.assignment.id, s.student.id, s.submittedAt) FROM AssignmentSubmission s "
            + "WHERE s.assignment.id IN :assignmentIds")
    List<SubmissionTime> findSubmissionTimes(@Param("assignmentIds") Collection<Long> assignmentIds);

    /** Submissions of some students to some courses in [from, to), newest first: the teachers' learning log. */
    @EntityGraph(attributePaths = {"assignment", "assignment.course"})
    @Query(value = "SELECT s FROM AssignmentSubmission s WHERE s.student.id IN :studentIds "
            + "AND s.assignment.course.id IN :courseIds AND s.submittedAt >= :from AND s.submittedAt < :to "
            + "ORDER BY s.submittedAt DESC, s.id DESC",
            countQuery = "SELECT COUNT(s) FROM AssignmentSubmission s WHERE s.student.id IN :studentIds "
                    + "AND s.assignment.course.id IN :courseIds AND s.submittedAt >= :from AND s.submittedAt < :to")
    Page<AssignmentSubmission> findLog(@Param("studentIds") Collection<Long> studentIds,
            @Param("courseIds") Collection<Long> courseIds,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable pageable);
}
