package com.example.english_app.entity.question;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "questions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_level", nullable = false)
    private CefrLevel cefrLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Skill skill;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false)
    private QuestionType questionType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content_json", columnDefinition = "jsonb", nullable = false)
    private String contentJson;

    @Column(name = "correct_answer", nullable = false, length = 500)
    private String correctAnswer;

    @Column(name = "timeout_seconds", nullable = false)
    private Integer timeoutSeconds;

    @Column(name = "difficulty_index", precision = 4, scale = 3)
    private BigDecimal difficultyIndex;

    /** IRT difficulty on the Elo scale; null until calibrated, then the anchor of {@code cefrLevel} is used. */
    @Column(name = "irt_difficulty", precision = 7, scale = 2)
    private BigDecimal irtDifficulty;

    @Column(name = "irt_response_count", nullable = false)
    @Builder.Default
    private Integer irtResponseCount = 0;

    @Column(name = "irt_calibrated_at")
    private LocalDateTime irtCalibratedAt;

    /**
     * Pre-generated media URL for placement listening questions. The transcript stays server-side
     * in contentJson and is never included in a learner-facing response.
     */
    @Column(name = "placement_audio_url", length = 1000)
    private String placementAudioUrl;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
