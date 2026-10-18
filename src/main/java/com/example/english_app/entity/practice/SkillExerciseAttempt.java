package com.example.english_app.entity.practice;

import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A student's attempt at one exercise version. At most one IN_PROGRESS attempt per student and exercise; submitting
 * grades it once. Its id is the source reference of the learning event and the result of an assignment submission.
 */
@Entity
@Table(name = "skill_exercise_attempts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillExerciseAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id", nullable = false)
    private SkillExercise exercise;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    /** 1 for the student's first attempt at this exercise, then 2, 3… */
    @Column(name = "attempt_no", nullable = false)
    private Short attemptNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    @Builder.Default
    private ExerciseAttemptStatus status = ExerciseAttemptStatus.IN_PROGRESS;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    /** Server-measured, capped at 30 minutes. */
    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    /** Listening: how many times the student played the audio, as reported by the app. */
    @Column(name = "listen_count")
    private Short listenCount;

    @Column(name = "correct_count")
    private Short correctCount;

    @Column(name = "total_count")
    private Short totalCount;

    /** 0–100. */
    private Short score;

    /** The student had already submitted this exercise in the previous 24 hours (lowers the evidence weight). */
    @Column(name = "repeat_within_24h", nullable = false)
    @Builder.Default
    private Boolean repeatWithin24h = false;
}
