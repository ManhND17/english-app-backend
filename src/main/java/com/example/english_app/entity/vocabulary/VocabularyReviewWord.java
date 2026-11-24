package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One word of a review session: its exercises are merged into one rating and FSRS is updated once. */
@Entity
@Table(name = "vocabulary_review_words")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VocabularyReviewWord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vocabulary_id", nullable = false)
    private Vocabulary vocabulary;

    @Column(name = "recall_before", precision = 4, scale = 3)
    private BigDecimal recallBefore;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_before", nullable = false, length = 12)
    private LearningStatus statusBefore;

    @Column(name = "planned_exercises", nullable = false)
    private Short plannedExercises;

    @Enumerated(EnumType.STRING)
    @Column(length = 6)
    private ReviewRating rating;

    @Column(name = "stability_after", precision = 8, scale = 2)
    private BigDecimal stabilityAfter;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_after", length = 12)
    private LearningStatus statusAfter;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
