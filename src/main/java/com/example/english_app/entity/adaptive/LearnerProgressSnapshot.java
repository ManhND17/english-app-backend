package com.example.english_app.entity.adaptive;

import com.example.english_app.entity.enums.CefrLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Learner state at the end of one study day; rewritten (not accumulated) after every learning event of that day. */
@Entity
@Table(
        name = "learner_progress_snapshots",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_learner_progress_snapshot",
                columnNames = {"student_id", "snapshot_date"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LearnerProgressSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_level", length = 2)
    private CefrLevel cefrLevel;

    @Column(name = "overall_mastery", precision = 5, scale = 2)
    private BigDecimal overallMastery;

    /** {@code {"VOCABULARY": {"mastery": 71.2, "confidence": 0.82, "source": "PRACTICE"}}}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skills", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private String skills = "{}";

    @Column(name = "measured_seconds", nullable = false)
    @Builder.Default
    private Integer measuredSeconds = 0;

    @Column(name = "estimated_seconds", nullable = false)
    @Builder.Default
    private Integer estimatedSeconds = 0;

    @Column(name = "activity_count", nullable = false)
    @Builder.Default
    private Integer activityCount = 0;

    @Column(name = "current_streak", nullable = false)
    @Builder.Default
    private Integer currentStreak = 0;

    @Column(name = "roadmap_version")
    private Integer roadmapVersion;

    @Column(name = "roadmap_week")
    private Integer roadmapWeek;

    @Column(name = "completed_modules")
    private Integer completedModules;

    @Column(name = "total_modules")
    private Integer totalModules;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
