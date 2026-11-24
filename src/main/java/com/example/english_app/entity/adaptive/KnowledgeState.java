package com.example.english_app.entity.adaptive;

import com.example.english_app.entity.enums.KnowledgeComponentType;
import com.example.english_app.entity.enums.MasteryModel;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A learner's ability on one knowledge component: an Elo rating for a grammar point (or a skill without one), or a
 * Kalman mean and variance for scored skills.
 */
@Entity
@Table(name = "knowledge_states")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KnowledgeState {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kc_type", nullable = false, length = 16)
    private KnowledgeComponentType kcType;

    @Column(name = "kc_key", nullable = false, length = 50)
    private String kcKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MasteryModel model;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal rating;

    @Column(precision = 10, scale = 2)
    private BigDecimal variance;

    @Builder.Default
    @Column(name = "answer_count", nullable = false)
    private Integer answerCount = 0;

    @Column(name = "last_answered_at")
    private LocalDateTime lastAnsweredAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
