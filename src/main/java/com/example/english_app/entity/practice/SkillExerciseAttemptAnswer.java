package com.example.english_app.entity.practice;

import jakarta.persistence.*;
import lombok.*;

/** The student's answer to one question of a submitted attempt, with its grading. */
@Entity
@Table(name = "skill_exercise_attempt_answers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillExerciseAttemptAnswer {

    @EmbeddedId
    private SkillExerciseAttemptAnswerId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("attemptId")
    @JoinColumn(name = "attempt_id")
    private SkillExerciseAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("itemId")
    @JoinColumn(name = "item_id")
    private SkillExerciseItem item;

    /** Null when the question was left blank. */
    @Column(length = 500)
    private String answer;

    @Column(name = "is_correct", nullable = false)
    private Boolean correct;
}
