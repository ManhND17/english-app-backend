package com.example.english_app.repository.classroom;

import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import com.example.english_app.entity.classroom.TeachingMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TeachingMaterialRepository extends JpaRepository<TeachingMaterial, Long> {
    List<TeachingMaterial> findAllByCourseId(Long courseId);
    List<TeachingMaterial> findAllByTeacherId(Long teacherId);

    boolean existsByTeacherId(Long teacherId);

    /** Latest uploads to several courses, newest first, with their course. */
    @Query("SELECT m FROM TeachingMaterial m JOIN FETCH m.course WHERE m.course.id IN :courseIds ORDER BY m.uploadedAt DESC")
    List<TeachingMaterial> findRecentUploads(@Param("courseIds") Collection<Long> courseIds, Pageable pageable);

}
