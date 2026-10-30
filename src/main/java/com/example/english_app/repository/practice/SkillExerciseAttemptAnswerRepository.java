package com.example.english_app.repository.practice;

import java.time.LocalDateTime;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswer;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswerId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SkillExerciseAttemptAnswerRepository
        extends JpaRepository<SkillExerciseAttemptAnswer, SkillExerciseAttemptAnswerId> {

    List<SkillExerciseAttemptAnswer> findByIdAttemptId(Long attemptId);

    /** Answers per skill and question type in a time window, with how many were wrong (end-of-roadmap report). */
    @Query("""
            SELECT e.skill AS skill, i.itemType AS itemType, COUNT(ans) AS answered,
                   SUM(CASE WHEN ans.correct = false THEN 1 ELSE 0 END) AS wrong
            FROM SkillExerciseAttemptAnswer ans JOIN ans.attempt a JOIN a.exercise e JOIN ans.item i
            WHERE a.student.id = :studentId
              AND a.status = com.example.english_app.entity.enums.ExerciseAttemptStatus.SUBMITTED
              AND a.submittedAt >= :from AND a.submittedAt < :to
            GROUP BY e.skill, i.itemType
            """)
    List<ItemTypeStat> summarizeByItemType(
            @Param("studentId") Long studentId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    interface ItemTypeStat {
        PracticeSkill getSkill();

        ExerciseItemType getItemType();

        Long getAnswered();

        Long getWrong();
    }
}
