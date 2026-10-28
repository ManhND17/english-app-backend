package com.example.english_app.entity.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.FeedbackSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * End-of-roadmap report (docs/final_assessment): one per student and roadmap version, from the final test or from
 * skipping it. JSON columns follow final_assessment_design.md §4.1 (skills), §4.3 (feedback), §5.1 (recommendation).
 */
@Entity
@Table(
        name = "course_assessments",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_course_assessment_version",
                columnNames = {"student_id", "roadmap_version"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "roadmap_version", nullable = false)
    private Integer roadmapVersion;

    /** The final test session; null when the student skipped the test. */
    @Column(name = "session_id")
    private Long sessionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CourseAssessmentStatus status;

    @Builder.Default
    @Column(nullable = false)
    private Boolean skipped = false;

    /** The student skipped the placement test, so there is no "before" to compare with. */
    @Builder.Default
    @Column(name = "placement_skipped", nullable = false)
    private Boolean placementSkipped = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_before", length = 2)
    private CefrLevel cefrBefore;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_after", nullable = false, length = 2)
    private CefrLevel cefrAfter;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String skills;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String feedback;

    @Enumerated(EnumType.STRING)
    @Column(name = "feedback_source", length = 20)
    private FeedbackSource feedbackSource;

    @Builder.Default
    @Column(name = "feedback_attempts", nullable = false)
    private Short feedbackAttempts = 0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String recommendation;

    /** Roadmap version created from this report; null until the student confirms the next roadmap. */
    @Column(name = "next_roadmap_version")
    private Integer nextRoadmapVersion;

    @Column(name = "completed_at", nullable = false)
    private LocalDateTime completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
