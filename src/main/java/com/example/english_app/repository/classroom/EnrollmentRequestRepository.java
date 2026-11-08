package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface EnrollmentRequestRepository extends JpaRepository<EnrollmentRequest, Long> {

    @Query("SELECT er.course.id FROM EnrollmentRequest er WHERE er.id = :id")
    Optional<Long> findCourseIdById(@Param("id") Long id);

    /** Locks only enrollment_requests row; no outer joins so PostgreSQL accepts FOR UPDATE. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT er FROM EnrollmentRequest er WHERE er.id = :id")
    Optional<EnrollmentRequest> findByIdForUpdate(@Param("id") Long id);

    boolean existsByCourseIdAndStudentIdAndStatus(Long courseId, Long studentId, EnrollmentRequestStatus status);

    boolean existsByCourseIdAndStudentIdAndStatusIn(Long courseId, Long studentId, Collection<EnrollmentRequestStatus> statuses);

    Optional<EnrollmentRequest> findByCourseIdAndStudentIdAndStatus(Long courseId, Long studentId,
                                                                    EnrollmentRequestStatus status);

    long countByStudentIdAndStatus(Long studentId, EnrollmentRequestStatus status);

    long countByStudentIdAndStatusIn(Long studentId, Collection<EnrollmentRequestStatus> statuses);

    long countByCourseIdAndStatus(Long courseId, EnrollmentRequestStatus status);

    @EntityGraph(attributePaths = {"student", "course", "course.teacher"})
    List<EnrollmentRequest> findByCourseIdAndStatusOrderByCreatedAtAsc(Long courseId, EnrollmentRequestStatus status);

    @EntityGraph(attributePaths = {"course", "student"})
    List<EnrollmentRequest> findByStudentIdAndStatus(Long studentId, EnrollmentRequestStatus status);

    @EntityGraph(attributePaths = {"course", "student"})
    List<EnrollmentRequest> findByStudentIdAndStatusIn(Long studentId, Collection<EnrollmentRequestStatus> statuses);

    @EntityGraph(attributePaths = {"course"})
    List<EnrollmentRequest> findByStudentIdAndCourseIdInOrderByIdDesc(Long studentId, Collection<Long> courseIds);

    @EntityGraph(attributePaths = {"student", "course", "course.teacher", "decidedBy"})
    @Query("SELECT er FROM EnrollmentRequest er "
            + "WHERE (:status IS NULL OR er.status = :status) "
            + "AND (:courseId IS NULL OR er.course.id = :courseId)")
    Page<EnrollmentRequest> filterForAdmin(@Param("status") EnrollmentRequestStatus status,
                                           @Param("courseId") Long courseId,
                                           Pageable pageable);

    @EntityGraph(attributePaths = {"course", "course.teacher", "decidedBy"})
    @Query("SELECT er FROM EnrollmentRequest er "
            + "WHERE er.student.id = :studentId "
            + "AND (:status IS NULL OR er.status = :status)")
    Page<EnrollmentRequest> filterForStudent(@Param("studentId") Long studentId,
                                             @Param("status") EnrollmentRequestStatus status,
                                             Pageable pageable);

    @EntityGraph(attributePaths = {"course", "student"})
    @Query("SELECT er FROM EnrollmentRequest er "
            + "WHERE er.status = com.example.english_app.entity.enums.EnrollmentRequestStatus.PENDING")
    List<EnrollmentRequest> findAllPendingDetailed();

    @EntityGraph(attributePaths = {"course", "student"})
    @Query("SELECT er FROM EnrollmentRequest er "
            + "WHERE er.status = com.example.english_app.entity.enums.EnrollmentRequestStatus.PENDING "
            + "AND er.createdAt <= :cutoff")
    List<EnrollmentRequest> findPendingOlderThan(@Param("cutoff") LocalDateTime cutoff);
}

