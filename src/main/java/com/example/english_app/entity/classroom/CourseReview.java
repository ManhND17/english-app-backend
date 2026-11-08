package com.example.english_app.entity.classroom;

import com.example.english_app.entity.enums.CourseReviewPeriodType;
import com.example.english_app.entity.enums.CourseReviewStatus;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Entity
@Table(name = "course_reviews", uniqueConstraints = {
        @UniqueConstraint(name = "uq_course_reviews_period", columnNames = {"class_id", "student_id", "period_type", "period_index"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Enumerated(EnumType.STRING)
    @Column(name = "period_type", nullable = false, length = 10)
    private CourseReviewPeriodType periodType;

    @Column(name = "period_index", nullable = false)
    private Integer periodIndex;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Column(name = "due_at", nullable = false)
    private LocalDateTime dueAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private CourseReviewStatus status = CourseReviewStatus.PENDING;

    @Column(name = "overall_rating")
    private Integer overallRating;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skill_ratings", columnDefinition = "jsonb")
    private Map<String, Integer> skillRatings;

    @Column(name = "comment_text", columnDefinition = "TEXT")
    private String commentText;

    @Column(name = "comment_audio_url", length = 500)
    private String commentAudioUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "stats_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> statsSnapshot;

    @Column(name = "ai_draft", nullable = false)
    @Builder.Default
    private boolean aiDraft = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private User reviewer;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "overdue_notified_at")
    private LocalDateTime overdueNotifiedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
