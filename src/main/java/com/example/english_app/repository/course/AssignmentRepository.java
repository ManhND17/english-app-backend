package com.example.english_app.repository.course;

import com.example.english_app.entity.course.Assignment;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PlanName;
import java.time.LocalDateTime;
import java.util.Collection;

@Repository
public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assignment a where a.id = :id")
    Optional<Assignment> findByIdForUpdate(@Param("id") Long id);
    
    List<Assignment> findAllByCourseId(Long courseId);

    long countByCourseId(Long courseId);

    List<Assignment> findAllByTeacherId(Long teacherId);

    boolean existsByTeacherId(Long teacherId);

    boolean existsByModuleTypeAndRefId(ModuleType moduleType, Long refId);

    /** An open assignment (already available) of an active course the student is ACTIVE in points at the item. */
    @Query("SELECT COUNT(a) > 0 FROM Assignment a " +
            "JOIN CourseStudent cs ON cs.course = a.course " +
            "WHERE cs.student.id = :studentId " +
            "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
            "AND a.course.isActive = true " +
            "AND (a.availableFrom IS NULL OR a.availableFrom <= CURRENT_TIMESTAMP) " +
            "AND a.moduleType = :moduleType " +
            "AND a.refId = :refId")
    boolean existsByStudentIdAndModuleTypeAndRefId(
            @Param("studentId") Long studentId,
            @Param("moduleType") ModuleType moduleType,
            @Param("refId") Long refId);

    @Query("SELECT a FROM Assignment a WHERE a.course.id = :courseId " +
            "AND(:keyword IS NULL OR LOWER(a.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))")
    Page<Assignment> findAllByCourseIdWithKeyword(
            @Param("courseId") Long courseId,
            @Param("keyword") String keyword,
            Pageable pageable);

    /** The student's view of a course: only assignments already open (a weekly plan opens each day's work on its day). */
    @Query("SELECT a FROM Assignment a WHERE a.course.id = :courseId AND (a.availableFrom IS NULL OR a.availableFrom <= CURRENT_TIMESTAMP) " +
            "AND(:keyword IS NULL OR LOWER(a.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))")
    Page<Assignment> findOpenByCourseIdWithKeyword(
            @Param("courseId") Long courseId,
            @Param("keyword") String keyword,
            Pageable pageable);

    /** A student who has not submitted an assignment due soon (the reminder job). */
    record DueReminder(Long assignmentId, String title, LocalDateTime deadlineAt, Long courseId,
                       PlanName requiredPlan, Long studentId) {
    }

    @Query("SELECT new com.example.english_app.repository.course.AssignmentRepository$DueReminder("
            + "a.id, a.title, a.deadlineAt, c.id, c.requiredPlan, cs.student.id) "
            + "FROM Assignment a JOIN a.course c, CourseStudent cs "
            + "WHERE cs.course = c AND c.isActive = true "
            + "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE "
            + "AND cs.student.isActive = true AND cs.student.deletedAt IS NULL "
            + "AND a.deadlineAt > :from AND a.deadlineAt <= :until AND (a.availableFrom IS NULL OR a.availableFrom <= CURRENT_TIMESTAMP) "
            + "AND NOT EXISTS (SELECT 1 FROM AssignmentSubmission s WHERE s.assignment = a AND s.student = cs.student)")
    List<DueReminder> findDueReminders(@Param("from") LocalDateTime from,
                                       @Param("until") LocalDateTime until);

    /** Students never see an assignment before it opens ({@code availableFrom}); null = open at once. */
    String STUDENT_SCOPE = "FROM Assignment a JOIN a.course c WHERE c.isActive = true " +
            "AND (a.availableFrom IS NULL OR a.availableFrom <= CURRENT_TIMESTAMP) " +
            "AND EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course = c AND cs.student.id = :studentId " +
            "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE) ";
    String NEAREST_DEADLINE_FIRST = " ORDER BY a.deadlineAt ASC NULLS LAST, a.id DESC";
    /**
     * STUDENT_SCOPE limited to the courses the student's plan lets them open ({@code attendablePlans}): after a plan
     * lapses and before the nightly job deactivates the enrollment, such a course would otherwise be listed and
     * then refused with STUDENT_PLAN_TOO_LOW. READABLE_SCOPE also keeps ENDED courses whatever the plan: their former
     * students may read assignments and grades, but nothing there is still to do, so the to-do queries use the former.
     * Like AssignmentSubmissionService, an ENDED course only keeps an assignment whose approved extension is still open.
     */
    String ATTENDABLE_SCOPE = STUDENT_SCOPE + "AND c.requiredPlan IN :attendablePlans "
            + "AND (c.status <> com.example.english_app.entity.enums.CourseStatus.ENDED "
            + "OR EXISTS (SELECT 1 FROM AssignmentExtension ext WHERE ext.assignment = a AND ext.student.id = :studentId "
            + "AND ext.status = com.example.english_app.entity.enums.AssignmentExtensionStatus.APPROVED "
            + "AND ext.requestedDeadline >= CURRENT_TIMESTAMP)) ";
    String READABLE_SCOPE = STUDENT_SCOPE + "AND (c.requiredPlan IN :attendablePlans "
            + "OR c.status = com.example.english_app.entity.enums.CourseStatus.ENDED) ";

    /** Assignments of every active course the student is ACTIVE in, nearest deadline first. */
    @Query(value = "SELECT a " + READABLE_SCOPE + NEAREST_DEADLINE_FIRST,
            countQuery = "SELECT COUNT(a) " + READABLE_SCOPE)
    Page<Assignment> findAllForStudent(@Param("studentId") Long studentId,
            @Param("attendablePlans") Collection<PlanName> attendablePlans,
            Pageable pageable);

    /** Same scope, only assignments the student has not submitted yet. */
    @Query(value = "SELECT a " + ATTENDABLE_SCOPE + "AND NOT EXISTS (SELECT 1 FROM AssignmentSubmission s " +
            "WHERE s.assignment = a AND s.student.id = :studentId)" + NEAREST_DEADLINE_FIRST,
            countQuery = "SELECT COUNT(a) " + ATTENDABLE_SCOPE + "AND NOT EXISTS (SELECT 1 FROM AssignmentSubmission s " +
                    "WHERE s.assignment = a AND s.student.id = :studentId)")
    Page<Assignment> findNotSubmittedForStudent(@Param("studentId") Long studentId,
            @Param("attendablePlans") Collection<PlanName> attendablePlans,
            Pageable pageable);

    String NOT_SUBMITTED = "AND NOT EXISTS (SELECT 1 FROM AssignmentSubmission s "
            + "WHERE s.assignment = a AND s.student.id = :studentId) ";

    /** Not-submitted assignments due in [from, until), nearest deadline first (read-only, used by Today Plan). */
    @Query("SELECT a " + ATTENDABLE_SCOPE + NOT_SUBMITTED
            + "AND a.deadlineAt >= :from AND a.deadlineAt < :until ORDER BY a.deadlineAt ASC, a.id ASC")
    List<Assignment> findNotSubmittedDueBetween(@Param("studentId") Long studentId,
            @Param("attendablePlans") Collection<PlanName> attendablePlans,
            @Param("from") LocalDateTime from, @Param("until") LocalDateTime until,
            Pageable pageable);

    /** Not-submitted assignments already past their deadline, most recently overdue first (read-only). */
    @Query("SELECT a " + ATTENDABLE_SCOPE + NOT_SUBMITTED
            + "AND a.deadlineAt < :now ORDER BY a.deadlineAt DESC, a.id DESC")
    List<Assignment> findNotSubmittedOverdue(@Param("studentId") Long studentId,
            @Param("attendablePlans") Collection<PlanName> attendablePlans,
            @Param("now") LocalDateTime now, Pageable pageable);

    /** Latest create/update time among assignments of the student's active courses (read-only). */
    @Query("SELECT MAX(COALESCE(a.updatedAt, a.createdAt)) " + STUDENT_SCOPE)
    LocalDateTime findLatestChangeForStudent(@Param("studentId") Long studentId);

    /** Same scope, only assignments whose submission by the student has one of the given statuses. */
    @Query(value = "SELECT a " + READABLE_SCOPE + "AND EXISTS (SELECT 1 FROM AssignmentSubmission s " +
            "WHERE s.assignment = a AND s.student.id = :studentId AND s.status IN :statuses)" + NEAREST_DEADLINE_FIRST,
            countQuery = "SELECT COUNT(a) " + READABLE_SCOPE + "AND EXISTS (SELECT 1 FROM AssignmentSubmission s " +
                    "WHERE s.assignment = a AND s.student.id = :studentId AND s.status IN :statuses)")
    Page<Assignment> findForStudentBySubmissionStatus(@Param("studentId") Long studentId,
            @Param("attendablePlans") Collection<PlanName> attendablePlans,
            @Param("statuses") Collection<AssignmentSubmissionStatus> statuses,
            Pageable pageable);

    /**
     * Whether the exercise is assigned to the student in one of the active courses they are ACTIVE in: such a
     * student may still do that exact version after it has been archived (replaced or hidden).
     */
    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END " + STUDENT_SCOPE +
           "AND a.moduleType IN (com.example.english_app.entity.enums.ModuleType.READING, " +
           "com.example.english_app.entity.enums.ModuleType.LISTENING, " +
           "com.example.english_app.entity.enums.ModuleType.GRAMMAR) AND a.refId = :exerciseId")
    boolean isSkillExerciseAssigned(@Param("studentId") Long studentId, @Param("exerciseId") Long exerciseId);

    /**
     * Word-list assignments of the topic in the active courses the student is ACTIVE in, not yet graded for the
     * student, nearest deadline first: the reminder on the topic screen.
     */
    @Query("SELECT a FROM Assignment a JOIN a.course c WHERE a.moduleType = " +
           "com.example.english_app.entity.enums.ModuleType.VOCABULARY AND a.refId = :topicId " +
           "AND a.vocabularyIds IS NOT NULL AND c.isActive = true AND c.requiredPlan IN :attendablePlans " +
           "AND (a.availableFrom IS NULL OR a.availableFrom <= CURRENT_TIMESTAMP) " +
           "AND EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course = c AND cs.student.id = :studentId " +
           "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE) " +
           "AND NOT EXISTS (SELECT 1 FROM AssignmentSubmission s WHERE s.assignment = a " +
           "AND s.student.id = :studentId AND s.status = com.example.english_app.entity.enums.AssignmentSubmissionStatus.GRADED) " +
           "ORDER BY a.deadlineAt ASC NULLS LAST, a.id")
    List<Assignment> findOpenVocabularyAssignments(@Param("studentId") Long studentId, @Param("topicId") Long topicId,
            @Param("attendablePlans") Collection<PlanName> attendablePlans);

    /** Assignments of several courses whose deadline falls in [from, to]. */
    List<Assignment> findByCourseIdInAndDeadlineAtBetween(Collection<Long> courseIds,
            LocalDateTime from, LocalDateTime to);

    /** All assignments of several courses, with their course, newest first. */
    @Query("SELECT a FROM Assignment a JOIN FETCH a.course WHERE a.course.id IN :courseIds ORDER BY a.id DESC")
    List<Assignment> findByCourseIdInOrderByIdDesc(@Param("courseIds") Collection<Long> courseIds);
}
