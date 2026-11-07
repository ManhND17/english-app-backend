package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.vocabulary.Topic;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;


public interface TopicRepository extends JpaRepository<Topic, Short> {
    List<Topic> findByNameEnContainingIgnoreCase(String nameEn);

    List<Topic> findByNameViContainingIgnoreCase(String nameVi);

    boolean existsByNameEn(String nameEn);

    Optional<Topic> findByIdAndIsActiveTrue(Short id);

    boolean existsByNameVi(String nameVi);

    /** {@code systemOnly}: learners see the shared library only, never the course library (content_scope). */
    @Query("SELECT t FROM Topic t WHERE " +
        "(:isActive IS NULL OR t.isActive = :isActive) AND " +
        "(:systemOnly = false OR t.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM) AND " +
        "(:nameSearch IS NULL OR LOWER(t.nameEn) LIKE LOWER(CONCAT('%', CAST(:nameSearch AS string), '%')) " +
        "OR LOWER(t.nameVi) LIKE LOWER(CONCAT('%', CAST(:nameSearch AS string), '%')))")
    Page<Topic> filterTopics(
            @Param("nameSearch") String nameSearch,
            @Param("isActive") Boolean isActive,
            @Param("systemOnly") boolean systemOnly,
            Pageable pageable);

    /** Personal roadmaps use the shared library only. */
    @Query("SELECT t FROM Topic t WHERE t.isActive = true AND t.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "AND (:cefrLevel IS NULL OR t.cefrLevel = :cefrLevel OR t.cefrLevel IS NULL) " +
           "AND (:categories IS NULL OR t.category IN :categories) " +
           "ORDER BY CASE WHEN :cefrLevel IS NOT NULL AND t.cefrLevel = :cefrLevel THEN 0 ELSE 1 END, t.id ASC")
    List<Topic> findForRoadmap(@Param("cefrLevel") CefrLevel cefrLevel,
                               @Param("categories") List<String> categories,
                               Pageable pageable);
}

