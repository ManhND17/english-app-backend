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
}
