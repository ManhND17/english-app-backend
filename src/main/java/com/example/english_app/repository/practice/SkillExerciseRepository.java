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

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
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

    /**
     * Published exercises of one skill and level the student has not submitted since {@code since}, best first:
     * on a topic of the current roadmap week ({@code roadmapTopicIds}, never empty), then on a grammar point the
     * student has never practised, then the newest (docs/skill_practice/skill_practice_database.md §4).
     */
    @Query("select e from SkillExercise e left join e.topic t left join e.grammarPoint g " +
           "where e.skill = :skill and e.cefrLevel = :cefr " +
           "and e.status = com.example.english_app.entity.enums.ExerciseStatus.PUBLISHED " +
           "and e.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "and not exists (select 1 from SkillExerciseAttempt a where a.exercise = e and a.student.id = :studentId " +
           "    and a.status = com.example.english_app.entity.enums.ExerciseAttemptStatus.SUBMITTED " +
           "    and a.submittedAt >= :since) " +
           "order by case when t.id in :roadmapTopicIds then 0 else 1 end, " +
           "case when g.id is not null and not exists (select 1 from SkillExerciseAttempt p " +
           "    where p.student.id = :studentId and p.exercise.grammarPoint = g) then 0 else 1 end, " +
           "e.publishedAt desc, e.id desc")
    List<SkillExercise> findSuggestions(@Param("studentId") Long studentId, @Param("skill") PracticeSkill skill,
            @Param("cefr") CefrLevel cefr, @Param("since") LocalDateTime since,
            @Param("roadmapTopicIds") Collection<Short> roadmapTopicIds, Pageable pageable);

    String PUBLISHED_FILTERED = "from SkillExercise e left join e.topic t left join e.grammarPoint g " +
            "where e.status = com.example.english_app.entity.enums.ExerciseStatus.PUBLISHED " +
            "and (:skill is null or e.skill = :skill) " +
            "and (:cefr is null or e.cefrLevel = :cefr) " +
            "and (:topicId is null or t.id = :topicId) " +
            "and (:grammarPointId is null or g.id = :grammarPointId) " +
            "and (:keyword is null or lower(e.title) like lower(concat('%', cast(:keyword as string), '%'))) " +
            "and (:systemOnly = false or e.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM) ";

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
            @Param("keyword") String keyword, @Param("preferredCefr") CefrLevel preferredCefr,
            @Param("systemOnly") boolean systemOnly, Pageable pageable);

    @Query("SELECT e.id FROM SkillExercise e WHERE e.skill = :skill " +
           "AND e.cefrLevel = :cefr AND e.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "AND e.status = com.example.english_app.entity.enums.ExerciseStatus.PUBLISHED " +
           "AND (:topicId IS NULL OR e.topic.id = :topicId) " +
           "AND (:requireAudio = false OR (e.audioUrl IS NOT NULL AND e.audioUrl != '')) " +
           "AND e.id NOT IN :excludeIds " +
           "ORDER BY e.publishedAt DESC, e.id DESC")
    List<Long> findCandidateIdsForRoadmap(
            @Param("skill") PracticeSkill skill,
            @Param("cefr") CefrLevel cefr,
            @Param("topicId") Short topicId,
            @Param("requireAudio") boolean requireAudio,
            @Param("excludeIds") Collection<Long> excludeIds,
            Pageable pageable);

    @Query("SELECT e.id FROM SkillExercise e WHERE e.skill = com.example.english_app.entity.enums.PracticeSkill.GRAMMAR " +
           "AND e.cefrLevel = :cefr AND e.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM " +
           "AND e.status = com.example.english_app.entity.enums.ExerciseStatus.PUBLISHED " +
           "AND e.grammarPoint.id = :grammarPointId " +
           "AND e.id NOT IN :excludeIds " +
           "ORDER BY e.publishedAt DESC, e.id DESC")
    List<Long> findGrammarCandidateIdsForRoadmap(
            @Param("cefr") CefrLevel cefr,
            @Param("grammarPointId") Short grammarPointId,
            @Param("excludeIds") Collection<Long> excludeIds,
            Pageable pageable);
}
