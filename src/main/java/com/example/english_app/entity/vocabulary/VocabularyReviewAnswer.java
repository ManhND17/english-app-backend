package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** The evidence of one word in one exercise; a matching exercise has one row per word, sharing the position. */
@Entity
@Table(name = "vocabulary_review_answers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VocabularyReviewAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "review_word_id", nullable = false)
    private VocabularyReviewWord reviewWord;

    @Column(nullable = false)
    private Short position;

    @Enumerated(EnumType.STRING)
    @Column(name = "exercise_type", nullable = false, length = 24)
    private VocabularyExerciseType exerciseType;

    @Enumerated(EnumType.STRING)
    @Column(name = "exercise_group", nullable = false, length = 12)
    private VocabularyExerciseGroup exerciseGroup;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode question;

    /** Never sent to the app before the answer. */
    @Column(name = "expected_answer", nullable = false, length = 500)
    private String expectedAnswer;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode hint;

    @Builder.Default
    @Column(name = "hint_provided", nullable = false)
    private Boolean hintProvided = false;

    @Builder.Default
    @Column(name = "hint_used", nullable = false)
    private Boolean hintUsed = false;

    @Column(length = 500)
    private String answer;

    private Boolean correct;

    @Column(name = "edit_distance")
    private Short editDistance;

    @Column(name = "response_ms")
    private Integer responseMs;

    @Enumerated(EnumType.STRING)
    @Column(length = 6)
    private ReviewRating rating;

    @Builder.Default
    @Column(name = "xp_earned", nullable = false)
    private Short xpEarned = 0;

    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    @Column(name = "answered_at")
    private LocalDateTime answeredAt;
}
