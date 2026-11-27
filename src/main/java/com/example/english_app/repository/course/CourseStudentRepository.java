package com.example.english_app.repository.course;

import com.example.english_app.entity.course.CourseStudent;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.PlanName;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CourseStudentRepository extends JpaRepository<CourseStudent, Long> {
    @EntityGraph(attributePaths = {"student"})
    @Query("SELECT cs FROM CourseStudent cs " +
            "WHERE cs.course.id = :courseId " +
            "AND (:status IS NULL OR cs.status = :status) " +
            "AND (:keyword IS NULL OR " +
            "     LOWER(cs.student.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "     LOWER(cs.student.email) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')))")
    Page<CourseStudent> filterStudentsInCourse(
            @Param("courseId") Long courseId,
            @Param("keyword") String keyword,
            @Param("status") CourseStudentStatus status,
            Pageable pageable);

    @EntityGraph(attributePaths = {"course"})
    @Query("SELECT cs FROM CourseStudent cs WHERE cs.student.id = :studentId " +
            "AND cs.status = :status AND cs.course.isActive = true")
    Page<CourseStudent> findAllByStudentIdAndStatus(@Param("studentId") Long studentId,
            @Param("status") CourseStudentStatus status, Pageable pageable);

    Optional<CourseStudent> findByCourseIdAndStudentId(Long courseId, Long studentId);

    boolean existsByCourseIdAndStudentId(Long courseId, Long studentId);

    List<CourseStudent> findByCourseId(Long courseId);

    boolean existsByCourseId(Long courseId);

    boolean existsByCourseIdAndStatus(Long courseId, CourseStudentStatus status);

    boolean existsByStudentIdAndStatusAndCourseTeacherId(Long studentId, CourseStudentStatus status, Long teacherId);

    List<CourseStudent> findByCourseIdAndStatus(Long courseId, CourseStudentStatus status);

    /** Same, with the students loaded, for lists that show their names. */
    @EntityGraph(attributePaths = "student")
    List<CourseStudent> findWithStudentByCourseIdAndStatus(Long courseId, CourseStudentStatus status);

    long countByCourseIdAndStatus(Long courseId, CourseStudentStatus status);

    /** Active courses the student is ACTIVE in. */
    @Query("SELECT cs.course FROM CourseStudent cs " +
           "WHERE cs.student.id = :studentId AND cs.status = 'ACTIVE' AND cs.course.isActive = true")
    List<com.example.english_app.entity.course.Course> findActiveCoursesByStudentId(@Param("studentId") Long studentId);

    /**
     * Checks if the student is an ACTIVE student in at least one active, non-ended course with requiredPlan taught by teacherId.
     */
    @Query("SELECT COUNT(cs) > 0 FROM CourseStudent cs " +
           "WHERE cs.student.id = :studentId " +
           "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
           "AND cs.course.teacher.id = :teacherId " +
           "AND cs.course.requiredPlan = :requiredPlan " +
           "AND cs.course.isActive = true " +
           "AND cs.course.status <> com.example.english_app.entity.enums.CourseStatus.ENDED")
    boolean hasActiveProMaxEnrollmentWithTeacher(
            @Param("studentId") Long studentId,
            @Param("teacherId") Long teacherId,
            @Param("requiredPlan") PlanName requiredPlan);

    /**
     * Find all distinct active, non-ended courses shared between a student and a teacher.
     */
    @Query("SELECT cs.course FROM CourseStudent cs " +
           "WHERE cs.student.id = :studentId " +
           "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
           "AND cs.course.teacher.id = :teacherId " +
           "AND cs.course.isActive = true " +
           "AND cs.course.status <> com.example.english_app.entity.enums.CourseStatus.ENDED")
    List<com.example.english_app.entity.course.Course> findSharedActiveCourses(
            @Param("studentId") Long studentId,
            @Param("teacherId") Long teacherId);

    /**
     * For a teacher: find all distinct active students in active, non-ended courses taught by this teacher.
     */
    @Query("SELECT DISTINCT cs.student FROM CourseStudent cs " +
           "WHERE cs.course.teacher.id = :teacherId " +
           "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
           "AND cs.course.isActive = true " +
           "AND cs.course.status <> com.example.english_app.entity.enums.CourseStatus.ENDED")
    List<com.example.english_app.entity.user.User> findActiveStudentsOfTeacher(@Param("teacherId") Long teacherId);

    /**
     * For a student: find all distinct teachers of active, non-ended courses where student is ACTIVE.
     */
    @Query("SELECT DISTINCT cs.course.teacher FROM CourseStudent cs " +
           "WHERE cs.student.id = :studentId " +
           "AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
           "AND cs.course.isActive = true " +
           "AND cs.course.status <> com.example.english_app.entity.enums.CourseStatus.ENDED " +
           "AND cs.course.teacher IS NOT NULL")
    List<com.example.english_app.entity.user.User> findActiveTeachersOfStudent(@Param("studentId") Long studentId);

    /**
     * The enrollments {@link #deactivateWithoutPlan} is about to deactivate, with their course and student. ENDED
     * courses are left out: their alumni keep read access without a plan.
     */
    @EntityGraph(attributePaths = {"course", "student"})
    @Query("SELECT cs FROM CourseStudent cs " +
           "WHERE cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
           "AND cs.course.id IN (SELECT c.id FROM Course c WHERE c.requiredPlan = :required " +
           "    AND c.status <> com.example.english_app.entity.enums.CourseStatus.ENDED) " +
           "AND NOT EXISTS (SELECT 1 FROM UserSubscription us WHERE us.user.id = cs.student.id " +
           "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE " +
           "    AND us.plan.name IN :covering AND us.endDate > :coveredSince)")
    List<CourseStudent> findActiveWithoutPlan(@Param("required") PlanName required,
           @Param("covering") Collection<PlanName> covering,
           @Param("coveredSince") LocalDateTime coveredSince);

    @Modifying
    @Query("UPDATE CourseStudent cs SET cs.status = com.example.english_app.entity.enums.CourseStudentStatus.INACTIVE, " +
           "cs.updatedAt = :now " +
           "WHERE cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE " +
           "AND cs.course.id IN (SELECT c.id FROM Course c WHERE c.requiredPlan = :required " +
           "    AND c.status <> com.example.english_app.entity.enums.CourseStatus.ENDED) " +
           "AND NOT EXISTS (SELECT 1 FROM UserSubscription us WHERE us.user.id = cs.student.id " +
           "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE " +
           "    AND us.plan.name IN :covering AND us.endDate > :coveredSince)")
    int deactivateWithoutPlan(@Param("required") PlanName required,
           @Param("covering") Collection<PlanName> covering,
           @Param("coveredSince") LocalDateTime coveredSince,
           @Param("now") LocalDateTime now);

    /** Active enrollments of several courses, with student and course. */
    @Query("SELECT cs FROM CourseStudent cs JOIN FETCH cs.student JOIN FETCH cs.course " +
            "WHERE cs.course.id IN :courseIds AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE")
    List<CourseStudent> findActiveInCourses(@Param("courseIds") java.util.Collection<Long> courseIds);

    /** Latest joins to several courses, newest first. */
    @Query("SELECT cs FROM CourseStudent cs JOIN FETCH cs.student JOIN FETCH cs.course " +
            "WHERE cs.course.id IN :courseIds ORDER BY cs.joinedAt DESC")
    List<CourseStudent> findRecentJoins(@Param("courseIds") java.util.Collection<Long> courseIds, Pageable pageable);

    /** Enrollments of one course, whatever their status. */
    record CourseCount(Long courseId, long total) {
    }

    @Query("SELECT new com.example.english_app.repository.course.CourseStudentRepository$CourseCount("
            + "cs.course.id, COUNT(cs)) FROM CourseStudent cs WHERE cs.course.id IN :courseIds GROUP BY cs.course.id")
    List<CourseCount> countByCourseIds(@Param("courseIds") Collection<Long> courseIds);

    @Query("SELECT cs.course.id FROM CourseStudent cs "
            + "WHERE cs.student.id = :studentId AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE")
    List<Long> findActiveCourseIdsByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT new com.example.english_app.repository.course.CourseStudentRepository$CourseCount("
            + "cs.course.id, COUNT(cs)) FROM CourseStudent cs "
            + "WHERE cs.course.id IN :courseIds AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE "
            + "GROUP BY cs.course.id")
    List<CourseCount> countActiveByCourseIds(@Param("courseIds") Collection<Long> courseIds);
}
