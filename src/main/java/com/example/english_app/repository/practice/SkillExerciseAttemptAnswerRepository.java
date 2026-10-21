package com.example.english_app.repository.practice;

import com.example.english_app.entity.practice.SkillExerciseAttemptAnswer;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswerId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SkillExerciseAttemptAnswerRepository
        extends JpaRepository<SkillExerciseAttemptAnswer, SkillExerciseAttemptAnswerId> {

    List<SkillExerciseAttemptAnswer> findByIdAttemptId(Long attemptId);
}
