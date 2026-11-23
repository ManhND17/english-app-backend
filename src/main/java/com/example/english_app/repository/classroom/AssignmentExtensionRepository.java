package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AssignmentExtensionRepository extends JpaRepository<AssignmentExtension, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ae FROM AssignmentExtension ae WHERE ae.id = :id")
    Optional<AssignmentExtension> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"assignment", "student", "decidedBy"})
    Optional<AssignmentExtension> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    @EntityGraph(attributePaths = {"assignment", "student", "decidedBy"})
    Optional<AssignmentExtension> findByAssignmentIdAndStudentIdAndStatus(
            Long assignmentId, Long studentId, AssignmentExtensionStatus status);

    @EntityGraph(attributePaths = {"assignment", "student"})
    List<AssignmentExtension> findByStudentIdAndAssignmentIdIn(Long studentId, Collection<Long> assignmentIds);

    @EntityGraph(attributePaths = {"assignment", "student"})
    @Query("SELECT ae FROM AssignmentExtension ae WHERE ae.student.id = :studentId "
            + "AND ae.assignment.id IN :assignmentIds AND ae.status = com.example.english_app.entity.enums.AssignmentExtensionStatus.APPROVED")
    List<AssignmentExtension> findApprovedByStudentIdAndAssignmentIdIn(
            @Param("studentId") Long studentId, @Param("assignmentIds") Collection<Long> assignmentIds);

    @EntityGraph(attributePaths = {"assignment", "student", "decidedBy"})
    @Query("SELECT ae FROM AssignmentExtension ae WHERE ae.assignment.course.id = :courseId "
            + "AND (:assignmentId IS NULL OR ae.assignment.id = :assignmentId) "
            + "AND (:status IS NULL OR ae.status = :status)")
    Page<AssignmentExtension> filterForTeacher(
            @Param("courseId") Long courseId,
            @Param("assignmentId") Long assignmentId,
            @Param("status") AssignmentExtensionStatus status,
            Pageable pageable);

    @Query("SELECT COUNT(ae) FROM AssignmentExtension ae WHERE ae.assignment.course.id = :courseId "
            + "AND ae.status = com.example.english_app.entity.enums.AssignmentExtensionStatus.REQUESTED")
    long countPendingByCourseId(@Param("courseId") Long courseId);

    @Query("SELECT COUNT(ae) FROM AssignmentExtension ae WHERE ae.assignment.course.id IN :courseIds "
            + "AND ae.status = com.example.english_app.entity.enums.AssignmentExtensionStatus.REQUESTED")
    long countPendingByCourseIds(@Param("courseIds") Collection<Long> courseIds);
}

