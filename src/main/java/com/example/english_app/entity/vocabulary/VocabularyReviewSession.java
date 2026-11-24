package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.VocabularyReviewMode;
import com.example.english_app.entity.enums.VocabularyReviewStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "vocabulary_review_sessions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VocabularyReviewSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private VocabularyReviewMode mode = VocabularyReviewMode.REVIEW;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private VocabularyReviewStatus status = VocabularyReviewStatus.IN_PROGRESS;

    @Column(name = "word_count", nullable = false)
    private Short wordCount;

    @Column(name = "exercise_count", nullable = false)
    private Short exerciseCount;

    @Builder.Default
    @Column(name = "correct_count", nullable = false)
    private Short correctCount = 0;

    @Builder.Default
    @Column(name = "xp_earned", nullable = false)
    private Integer xpEarned = 0;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
