package com.example.english_app.repository.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SkillExerciseRepository extends JpaRepository<SkillExercise, Long> {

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
