package com.example.english_app.entity.classroom;

import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Entity
@Table(name = "course_week_activities")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseWeekActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "week_id", nullable = false)
    private CourseWeek week;

    @Column(name = "day_of_week", nullable = false)
    private Short dayOfWeek; // 1 = Monday, ..., 7 = Sunday

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 20)
    private CourseActivityType activityType;

    @Column(name = "ref_id")
    private Long refId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vocabulary_ids", columnDefinition = "jsonb")
    private List<Long> vocabularyIds;

    @Column(name = "grammar_point_id")
    private Long grammarPointId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "material_ids", columnDefinition = "jsonb")
    private List<Long> materialIds;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Column(name = "custom_deadline_at")
    private LocalDateTime customDeadlineAt;

    @Column(name = "live_starts_at")
    private LocalTime liveStartsAt;

    @Column(name = "live_duration_minutes")
    private Short liveDurationMinutes;

    @Column(name = "live_meeting_url", length = 500)
    private String liveMeetingUrl;

    @Column(name = "live_recording_url", length = 500)
    private String liveRecordingUrl;

    @Column(name = "exact_starts_at")
    private LocalDateTime exactStartsAt;

    @Column(name = "exact_ends_at")
    private LocalDateTime exactEndsAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "live_status", length = 20)
    @Builder.Default
    private CourseLiveStatus liveStatus = CourseLiveStatus.SCHEDULED;

    @Column(name = "reschedule_reason", columnDefinition = "TEXT")
    private String rescheduleReason;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Short sortOrder = 0;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}

