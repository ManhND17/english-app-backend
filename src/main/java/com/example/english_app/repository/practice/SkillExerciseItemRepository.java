package com.example.english_app.repository.practice;

import com.example.english_app.entity.practice.SkillExerciseItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SkillExerciseItemRepository extends JpaRepository<SkillExerciseItem, Long> {

    List<SkillExerciseItem> findByExerciseIdOrderByPositionAsc(Long exerciseId);
}
