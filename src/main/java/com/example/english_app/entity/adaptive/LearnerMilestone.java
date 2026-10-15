package com.example.english_app.entity.adaptive;

import com.example.english_app.entity.enums.MilestoneType;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

/** An achievement is immutable and can be awarded only once per student/type/key. */
@Entity
@Table(
        name = "learner_milestones",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_learner_milestone",
                columnNames = {"student_id", "milestone_type", "milestone_key"}))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LearnerMilestone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "milestone_type", nullable = false, length = 30)
    private MilestoneType milestoneType;

    @Column(name = "milestone_key", nullable = false, length = 200)
    private String milestoneKey;

    @Column(name = "achieved_at", nullable = false)
    private LocalDateTime achievedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "source_event_id")
    private UUID sourceEventId;
}

