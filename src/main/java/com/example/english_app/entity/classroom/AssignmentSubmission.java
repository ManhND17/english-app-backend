package com.example.english_app.entity.classroom;

import com.example.english_app.entity.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;

@Entity
@Table(name = "assignment_submissions", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"assignment_id", "student_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignmentSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    /** The submitted result (practice log, speaking session, or a pre-V85 mini-game round); null for word lists. */
    @Column(name = "result_ref_id")
    private Long resultRefId;

    /** VOCABULARY: the per-word result frozen when submitted (VocabularyAssignmentService). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_snapshot", columnDefinition = "jsonb")
    private JsonNode resultSnapshot;

    @Column(name = "grading_revision", nullable = false)
    @Builder.Default
    private Long gradingRevision = 0L;

    /** System auto-graded score frozen upon submission; never overwritten. */
    @Column(name = "auto_score", precision = 5, scale = 2)
    private BigDecimal autoScore;

    /** Official effective grade: defaults to auto_score, overridden if teacher grades. */
    @Column(precision = 5, scale = 2)
    private BigDecimal score;

    /** Teacher who overrode the score, or null if using auto_score. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "score_overridden_by")
    private User scoreOverriddenBy;

    @Column(name = "score_overridden_at")
    private LocalDateTime scoreOverriddenAt;

    /** Whether submitted after the activity's scheduled day in the weekly syllabus. */
    @Column(nullable = false)
    @Builder.Default
    private Boolean late = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AssignmentSubmissionStatus status = AssignmentSubmissionStatus.SUBMITTED;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "teacher_comment_text", columnDefinition = "TEXT")
    private String teacherCommentText;

    @Column(name = "teacher_audio_comment_url", length = 500)
    private String teacherAudioCommentUrl;

    @Column(name = "commented_at")
    private LocalDateTime commentedAt;

    /** When the current grade was given: on submit for auto-graded skill exercises, else when the teacher graded. */
    @Column(name = "graded_at")
    private LocalDateTime gradedAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
