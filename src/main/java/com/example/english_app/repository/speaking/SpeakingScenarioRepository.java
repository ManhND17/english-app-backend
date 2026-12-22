package com.example.english_app.repository.speaking;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ScenarioReviewStatus;
import com.example.english_app.entity.speaking.SpeakingScenario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * System scenarios have {@code ownerId == null}; learner-created ones are private to their owner and must never
 * appear in the library, roadmap or course assignments.
 */
@Repository
public interface SpeakingScenarioRepository extends JpaRepository<SpeakingScenario, Integer> {

    @Query("SELECT s.id FROM SpeakingScenario s " +
           "WHERE s.cefrLevel = :cefrLevel " +
           "AND s.topic.id = :topicId " +
           "AND s.isActive = true " +
           "AND s.ownerId IS NULL " +
           "AND s.reviewStatus = com.example.english_app.entity.enums.ScenarioReviewStatus.APPROVED " +
           "AND s.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "ORDER BY s.id")
    List<Integer> findActiveIdsForRoadmap(
            @Param("cefrLevel") CefrLevel cefrLevel,
            @Param("topicId") Short topicId);

    Optional<SpeakingScenario> findByIdAndOwnerIdIsNull(Integer id);

    /** Approved system scenarios at a level that the student has never completed, outside the given IDs. */
    @Query("SELECT s FROM SpeakingScenario s " +
           "WHERE s.cefrLevel = :cefrLevel " +
           "AND s.isActive = true " +
           "AND s.ownerId IS NULL " +
           "AND s.deletedAt IS NULL " +
           "AND s.reviewStatus = com.example.english_app.entity.enums.ScenarioReviewStatus.APPROVED " +
           "AND s.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "AND s.id NOT IN :excludedIds " +
           "AND NOT EXISTS (SELECT 1 FROM SpeakingSession x WHERE x.student.id = :studentId " +
           "AND x.scenario.id = s.id AND x.status = 'COMPLETED') " +
           "ORDER BY s.id")
    List<SpeakingScenario> findPracticeSuggestions(
            @Param("studentId") Long studentId,
            @Param("cefrLevel") CefrLevel cefrLevel,
            @Param("excludedIds") Collection<Integer> excludedIds,
            Pageable pageable);

    /** Approved shared scenarios at a level outside {@code usedIds} (never empty), those on the preferred topic first. */
    @Query("SELECT s FROM SpeakingScenario s " +
           "WHERE s.cefrLevel = :cefrLevel " +
           "AND s.isActive = true " +
           "AND s.ownerId IS NULL " +
           "AND s.deletedAt IS NULL " +
           "AND s.reviewStatus = com.example.english_app.entity.enums.ScenarioReviewStatus.APPROVED " +
           "AND s.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "AND s.id NOT IN :usedIds " +
           "ORDER BY CASE WHEN s.topic.id = :preferredTopicId THEN 0 ELSE 1 END, s.id")
    List<SpeakingScenario> findUnusedSystemScenarios(
            @Param("cefrLevel") CefrLevel cefrLevel,
            @Param("preferredTopicId") Short preferredTopicId,
            @Param("usedIds") Collection<Integer> usedIds,
            Pageable pageable);

    boolean existsByIdAndOwnerIdIsNullAndReviewStatus(Integer id, ScenarioReviewStatus reviewStatus);

    boolean existsByTitleViAndOwnerIdIsNull(String titleVi);
    boolean existsByTitleEnAndOwnerIdIsNull(String titleEn);

    boolean existsByTitleViAndIdNotAndOwnerIdIsNull(String titleVi, Integer id);
    boolean existsByTitleEnAndIdNotAndOwnerIdIsNull(String titleEn, Integer id);

    @Query("SELECT s FROM SpeakingScenario s WHERE " +
           "((:custom = FALSE AND s.ownerId IS NULL) OR (:custom = TRUE AND s.ownerId IS NOT NULL AND s.deletedAt IS NULL)) AND " +
           "(:id IS NULL OR s.id = :id) AND " +
           "(:cefrLevel IS NULL OR s.cefrLevel = :cefrLevel) AND " +
           "(:topicId IS NULL OR s.topic.id = :topicId) AND " +
           // Learners (activeTopicOnly) see shared-library scenarios of active topics only.
           "(:activeTopicOnly = FALSE OR ((s.topic IS NULL OR s.topic.isActive = TRUE) " +
           "AND (s.ownerId IS NOT NULL OR s.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM))) AND " +
           "(:isActive IS NULL OR s.isActive = :isActive) AND " +
           "(:reviewStatus IS NULL OR s.reviewStatus = :reviewStatus) AND " +
           // A teacher (visibleTo) sees published scenarios plus their own drafts, pending or rejected ones.
           "(:visibleTo IS NULL OR s.reviewStatus = com.example.english_app.entity.enums.ScenarioReviewStatus.APPROVED " +
           "OR s.createdById = :visibleTo) AND " +
           "(:title IS NULL OR LOWER(s.titleVi) LIKE LOWER(CONCAT('%', CAST(:title AS string), '%')) " +
           "OR LOWER(s.titleEn) LIKE LOWER(CONCAT('%', CAST(:title AS string), '%')))")
    Page<SpeakingScenario> filterScenarios(
            @Param("custom") boolean custom,
            @Param("id") Integer id,
            @Param("title") String title,
            @Param("topicId") Short topicId,
            @Param("activeTopicOnly") boolean activeTopicOnly,
            @Param("isActive") Boolean isActive,
            @Param("cefrLevel") CefrLevel cefrLevel,
            @Param("reviewStatus") ScenarioReviewStatus reviewStatus,
            @Param("visibleTo") Long visibleTo,
            Pageable pageable
    );

    // Learner-created scenarios

    Page<SpeakingScenario> findByOwnerIdAndDeletedAtIsNull(Long ownerId, Pageable pageable);

    Optional<SpeakingScenario> findByIdAndOwnerIdAndDeletedAtIsNull(Integer id, Long ownerId);

    long countByOwnerIdAndDeletedAtIsNull(Long ownerId);

    boolean existsByOwnerIdAndTitleEnIgnoreCaseAndDeletedAtIsNull(Long ownerId, String titleEn);

    boolean existsByOwnerIdAndTitleEnIgnoreCaseAndIdNotAndDeletedAtIsNull(Long ownerId, String titleEn, Integer id);
}
