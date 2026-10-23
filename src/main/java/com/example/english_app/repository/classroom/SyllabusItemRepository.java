package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.SyllabusItem;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SyllabusItemRepository extends JpaRepository<SyllabusItem, Long> {

    /** Lessons keep existing without the material when it is deleted. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE SyllabusItem s SET s.material = null WHERE s.material.id = :materialId")
    int detachMaterial(@Param("materialId") Long materialId);
    @EntityGraph(attributePaths = {"topics"})
    List<SyllabusItem> findAllByCourseId(Long courseId);

    long countByCourseId(Long courseId);

    @Query("SELECT MAX(s.weekNumber) FROM SyllabusItem s WHERE s.course.id = :courseId")
    Short findLastWeek(@Param("courseId") Long courseId);

    @Query("SELECT s FROM SyllabusItem s WHERE s.course.id = :courseId " +
            "AND (:keyword IS NULL OR LOWER(s.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
            "AND (:weekNumber IS NULL OR s.weekNumber = :weekNumber)")
    Page<SyllabusItem> findAllByCourseIdWithFilters(
            @Param("courseId") Long courseId,
            @Param("keyword") String keyword,
            @Param("weekNumber") Short weekNumber,
            Pageable pageable);

    /** Topics of one course's syllabus week. One course per call: course and week must be matched as a pair. */
    @Query("SELECT t.id FROM SyllabusItem si JOIN si.topics t " +
           "WHERE si.course.id = :courseId AND si.weekNumber = :weekNumber")
    List<Long> findTopicIdsByCourseAndWeek(@Param("courseId") Long courseId, @Param("weekNumber") Short weekNumber);
}
