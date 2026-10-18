package com.example.english_app.entity.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One question of a skill exercise. {@code expectedAnswer}, {@code acceptedAnswers} and {@code explanationVi} are
 * never sent to the app before the attempt is submitted.
 */
@Entity
@Table(name = "skill_exercise_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillExerciseItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id", nullable = false)
    private SkillExercise exercise;

    /** 1–8, the order inside the exercise. */
    @Column(nullable = false)
    private Short position;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private ExerciseItemType itemType;

    /** What the app shows, shaped by the item type, e.g. {@code {"question": "..."}}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode prompt;

    /** Keyed choices {@code [{"key": "A", "text": "..."}]}; null for typed answers. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode options;

    @Column(name = "expected_answer", nullable = false, length = 500)
    private String expectedAnswer;

    /** Other answers graded as right (typed items), as a JSON array of strings. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accepted_answers", columnDefinition = "jsonb")
    private JsonNode acceptedAnswers;

    @Column(name = "explanation_vi", columnDefinition = "TEXT")
    private String explanationVi;
}
