package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.Course;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.example.english_app.entity.enums.PlanName;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.Modifying;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {
    boolean existsByRequiredPlan(PlanName requiredPlan);

    List<Course> findByStatusAndIsActiveTrue(com.example.english_app.entity.enums.CourseStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> findByIdForUpdate(@Param("id") Long id);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM class_students WHERE class_id=:id) " +
            "OR EXISTS(SELECT 1 FROM assignments WHERE class_id=:id) " +
            "OR EXISTS(SELECT 1 FROM teaching_materials WHERE class_id=:id) " +
            "OR EXISTS(SELECT 1 FROM syllabus_items WHERE class_id=:id)", nativeQuery = true)
    boolean hasDependentData(@Param("id") Long id);

    Page<Course> findAllByTeacherId(Long teacherId, Pageable pageable);

    boolean existsByTeacherId(Long teacherId);

    List<Course> findAllByIsActiveTrue();

    @EntityGraph(attributePaths = {"teacher"})
    @Query("SELECT c FROM Course c WHERE c.isActive = true "
            + "AND c.status IN (com.example.english_app.entity.enums.CourseStatus.ENROLLING, "
            + "com.example.english_app.entity.enums.CourseStatus.IN_PROGRESS)")
    List<Course> findEligibleForEnrollmentWithTeacher();

    /** Courses open to learners (enrolling or running), per required plan; a null plan is a Premium course. */
    record PlanCourses(PlanName plan, Long total) {
    }

    @Query("SELECT new com.example.english_app.repository.classroom.CourseRepository$PlanCourses("
            + "c.requiredPlan, COUNT(c)) FROM Course c WHERE c.isActive = true "
            + "AND c.status IN (com.example.english_app.entity.enums.CourseStatus.ENROLLING, "
            + "com.example.english_app.entity.enums.CourseStatus.IN_PROGRESS) GROUP BY c.requiredPlan")
    List<PlanCourses> countOpenByRequiredPlan();

    /**
     * Moves courses forward along DRAFT → ENROLLING → IN_PROGRESS → ENDED by their dates, never backward (a status
     * the admin set by hand stays unless a later date says it should move on).
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Course c SET c.status = com.example.english_app.entity.enums.CourseStatus.ENDED "
            + "WHERE c.status <> com.example.english_app.entity.enums.CourseStatus.ENDED "
            + "AND c.endDate IS NOT NULL AND c.endDate < :today")
    int endFinishedCourses(@Param("today") LocalDate today);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Course c SET c.status = com.example.english_app.entity.enums.CourseStatus.IN_PROGRESS "
            + "WHERE c.status IN (com.example.english_app.entity.enums.CourseStatus.DRAFT, "
            + "com.example.english_app.entity.enums.CourseStatus.ENROLLING) "
            + "AND c.startDate IS NOT NULL AND c.startDate <= :today "
            + "AND (c.endDate IS NULL OR c.endDate >= :today)")
    int startCourses(@Param("today") LocalDate today);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Course c SET c.status = com.example.english_app.entity.enums.CourseStatus.ENROLLING "
            + "WHERE c.status = com.example.english_app.entity.enums.CourseStatus.DRAFT "
            + "AND c.enrollmentOpenAt IS NOT NULL AND c.enrollmentOpenAt <= :today "
            + "AND (c.startDate IS NULL OR c.startDate > :today)")
    int openEnrollment(@Param("today") LocalDate today);

    /** Every course a teacher runs, with the teacher, for the teacher dashboard. */
    @Query("SELECT c FROM Course c JOIN FETCH c.teacher WHERE c.teacher.id = :teacherId ORDER BY c.id ASC")
    List<Course> findByTeacherIdOrderByIdAsc(@Param("teacherId") Long teacherId);
}
