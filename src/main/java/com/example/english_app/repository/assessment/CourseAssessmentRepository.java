package com.example.english_app.repository.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CourseAssessmentRepository extends JpaRepository<CourseAssessment, Long> {

    boolean existsByStudentIdAndRoadmapVersion(Long studentId, Integer roadmapVersion);

    Optional<CourseAssessment> findByStudentIdAndRoadmapVersion(Long studentId, Integer roadmapVersion);

    /** A student's own report; empty for someone else's, so callers answer 404 either way. */
    Optional<CourseAssessment> findByIdAndStudentId(Long id, Long studentId);

    List<CourseAssessment> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM CourseAssessment a WHERE a.id = :id")
    Optional<CourseAssessment> findByIdForUpdate(@Param("id") Long id);

    /** Latest final assessments of several students, newest first. */
    List<CourseAssessment> findByStudentIdInOrderByCompletedAtDesc(java.util.Collection<Long> studentIds,
            org.springframework.data.domain.Pageable pageable);
}
