package com.example.english_app.entity.adaptive;

import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One recommendation shown in a daily plan and what came of it (adaptive v2 §4.5). */
@Entity
@Table(name = "recommendation_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendationEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "plan_item_id")
    private Long planItemId;

    @Column(name = "recommendation_id", nullable = false, length = 64)
    private String recommendationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TodayPlanItemType type;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private LearnerSkill skill;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode target;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode features;

    /** The density the plan was ordered by. */
    @Column(nullable = false, precision = 10, scale = 6)
    private BigDecimal score;

    /** Probability the item was chosen: 1 for the deterministic plan. */
    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal propensity;

    @Column(name = "algorithm_version", nullable = false, length = 20)
    private String algorithmVersion;

    @Column(name = "shown_at", nullable = false)
    private LocalDateTime shownAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "mastery_before", precision = 5, scale = 2)
    private BigDecimal masteryBefore;

    @Column(name = "mastery_after", precision = 5, scale = 2)
    private BigDecimal masteryAfter;

    @Column(precision = 5, scale = 4)
    private BigDecimal reward;

    @Column(name = "reward_applied_at")
    private LocalDateTime rewardAppliedAt;
}
