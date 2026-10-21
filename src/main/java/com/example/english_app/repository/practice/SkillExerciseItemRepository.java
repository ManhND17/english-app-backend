package com.example.english_app.repository.practice;

import com.example.english_app.entity.practice.SkillExerciseItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SkillExerciseItemRepository extends JpaRepository<SkillExerciseItem, Long> {

    List<SkillExerciseItem> findAllByExerciseIdOrderByPositionAsc(Long exerciseId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM SkillExerciseItem item WHERE item.exercise.id = :exerciseId")
    void deleteAllByExerciseId(@Param("exerciseId") Long exerciseId);
}
