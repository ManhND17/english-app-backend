package com.example.english_app.repository.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SkillExerciseRepository extends JpaRepository<SkillExercise, Long> {

    @EntityGraph(attributePaths = {"topic", "grammarPoint", "createdBy", "publishedBy", "previousVersion"})
    @Query("SELECT exercise FROM SkillExercise exercise WHERE exercise.id = :id")
    Optional<SkillExercise> findDetailedById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT exercise FROM SkillExercise exercise WHERE exercise.id = :id")
    Optional<SkillExercise> findByIdForUpdate(@Param("id") Long id);

    Optional<SkillExercise> findByPreviousVersionId(Long previousVersionId);

    boolean existsByPreviousVersionId(Long previousVersionId);

    @EntityGraph(attributePaths = {"topic", "grammarPoint", "createdBy", "publishedBy", "previousVersion"})
    @Query("SELECT exercise FROM SkillExercise exercise WHERE "
            + "(:skill IS NULL OR exercise.skill = :skill) AND "
            + "(:cefrLevel IS NULL OR exercise.cefrLevel = :cefrLevel) AND "
            + "(:status IS NULL OR exercise.status = :status) AND "
            + "(:topicId IS NULL OR exercise.topic.id = :topicId) AND "
            + "(:grammarPointId IS NULL OR exercise.grammarPoint.id = :grammarPointId) AND "
            + "(:keyword IS NULL OR LOWER(exercise.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))" )
    Page<SkillExercise> filterAdmin(
            @Param("skill") PracticeSkill skill,
            @Param("cefrLevel") CefrLevel cefrLevel,
            @Param("status") ExerciseStatus status,
            @Param("topicId") Short topicId,
            @Param("grammarPointId") Short grammarPointId,
            @Param("keyword") String keyword,
            Pageable pageable);

    String PUBLISHED_FILTERED = "from SkillExercise e left join e.topic t left join e.grammarPoint g " +
            "where e.status = com.example.english_app.entity.enums.ExerciseStatus.PUBLISHED " +
            "and (:skill is null or e.skill = :skill) " +
            "and (:cefr is null or e.cefrLevel = :cefr) " +
            "and (:topicId is null or t.id = :topicId) " +
            "and (:grammarPointId is null or g.id = :grammarPointId) ";

    /**
     * Published exercises matching the optional filters; those of {@code preferredCefr} (the student's level in
     * the skill) come first, so the default list is a suggestion without hiding the other levels.
     */
    @EntityGraph(attributePaths = {"topic", "grammarPoint"})
    @Query(value = "select e " + PUBLISHED_FILTERED +
                   "order by case when e.cefrLevel = :preferredCefr then 0 else 1 end, " +
                   "e.cefrLevel, e.publishedAt desc, e.id desc",
           countQuery = "select count(e) " + PUBLISHED_FILTERED)
    Page<SkillExercise> findPublished(@Param("skill") PracticeSkill skill, @Param("cefr") CefrLevel cefr,
            @Param("topicId") Short topicId, @Param("grammarPointId") Short grammarPointId,
            @Param("preferredCefr") CefrLevel preferredCefr, Pageable pageable);
}
