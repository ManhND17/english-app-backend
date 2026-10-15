package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.GameType;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * One of the four questions of a word round. The backend builds the question when the round starts and grades the
 * answer against {@code expectedAnswer}, which is never sent to the app.
 */
@Entity
@Table(name = "minigame_round_questions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MinigameRoundQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "round_id", nullable = false)
    private MinigameRound round;

    /** 1–4, the order the questions are played in. */
    @Column(nullable = false)
    private Short position;

    @Enumerated(EnumType.STRING)
    @Column(name = "game_type", nullable = false, length = 32)
    private GameType gameType;

    /** What the app shows, e.g. {@code {"word": "luggage", "imageUrl": "..."}}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode prompt;

    /** Keyed choices {@code [{"key": "A", "text": "..."}]}; null for typed answers. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode options;

    @Column(name = "expected_answer", nullable = false)
    private String expectedAnswer;

    private String answer;

    @Column(name = "is_correct")
    private Boolean correct;

    @Column(name = "xp_earned", nullable = false)
    @Builder.Default
    private Short xpEarned = 0;

    @Column(name = "attempt_id", length = 64)
    private String attemptId;

    /** When the question was handed to the app; the answer time is measured from here on the server clock. */
    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    @Column(name = "answered_at")
    private LocalDateTime answeredAt;
}
