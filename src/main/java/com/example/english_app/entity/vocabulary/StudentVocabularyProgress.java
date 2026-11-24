package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.FsrsState;
import java.math.BigDecimal;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "student_vocabulary_progress", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"student_id", "vocabulary_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentVocabularyProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vocabulary_id", nullable = false)
    private Vocabulary vocabulary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private LearningStatus status = LearningStatus.NEW;

    @Column(name = "next_review_at")
    private LocalDateTime nextReviewAt;

    @Column(name = "correct_count", nullable = false)
    @Builder.Default
    private Short correctCount = 0;

    @Column(name = "incorrect_count", nullable = false)
    @Builder.Default
    private Short incorrectCount = 0;

    @Column(name = "last_practiced_at")
    private LocalDateTime lastPracticedAt;

    /** FSRS stability in days: the time for recall to fall to 90%. */
    @Column(name = "fsrs_stability", precision = 8, scale = 2)
    private BigDecimal fsrsStability;

    @Column(name = "fsrs_difficulty", precision = 4, scale = 2)
    private BigDecimal fsrsDifficulty;

    @Enumerated(EnumType.STRING)
    @Column(name = "fsrs_state", length = 10)
    private FsrsState fsrsState;

    @Column(name = "last_review_at")
    private LocalDateTime lastReviewAt;

    /** Typed exercises answered right without a hint, counted only when 7+ days apart (MASTERED needs 2). */
    @Column(name = "typed_correct_count", nullable = false)
    @Builder.Default
    private Short typedCorrectCount = 0;

    @Column(name = "last_typed_correct_at")
    private LocalDateTime lastTypedCorrectAt;

    /** Usage exercises answered right without a hint, at most one a day (PROFICIENT needs 2). */
    @Column(name = "usage_correct_count", nullable = false)
    @Builder.Default
    private Short usageCorrectCount = 0;

    @Column(name = "last_usage_correct_at")
    private LocalDateTime lastUsageCorrectAt;

    @Column(name = "status_changed_at")
    private LocalDateTime statusChangedAt;
}
