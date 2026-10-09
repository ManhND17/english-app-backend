package com.example.english_app.entity.adaptive;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.time.LocalDateTime;

/** One generated roadmap of a student (V70). The current one has no {@code supersededAt}. */
@Entity
@Table(
        name = "roadmap_versions",
        uniqueConstraints = @UniqueConstraint(name = "uk_roadmap_versions", columnNames = {"student_id", "version"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoadmapVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    /** Same number as {@code student_onboarding.roadmap_generation_version} and {@code roadmap_module_progress}. */
    @Column(name = "version", nullable = false)
    private Integer roadmapVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "roadmap_json", nullable = false, columnDefinition = "jsonb")
    private String roadmapJson;

    @Column(name = "cefr_level", length = 5)
    private String cefrLevel;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @Column(name = "superseded_at")
    private LocalDateTime supersededAt;
}
