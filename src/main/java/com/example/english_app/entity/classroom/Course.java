package com.example.english_app.entity.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "classes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_target")
    private CefrLevel cefrTarget;

    /** Lowest plan a student needs to be enrolled; higher plans may join too. */
    @Enumerated(EnumType.STRING)
    @Column(name = "required_plan", nullable = false, length = 20)
    @Builder.Default
    private PlanName requiredPlan = PlanName.PREMIUM;

    @Column(name = "max_students", nullable = false)
    @Builder.Default
    private Short maxStudents = 30;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private CourseStatus status = CourseStatus.DRAFT;

    @Column(name = "enrollment_open_at")
    private LocalDate enrollmentOpenAt;

    @Column(name = "enrollment_close_at")
    private LocalDate enrollmentCloseAt;

    /** Teaser shown on the student catalog; falls back to a trimmed description when null. */
    @Column(name = "short_description", length = 300)
    private String shortDescription;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    /** Admin-curated "featured" flag: featured courses lead the student catalog. */
    @Column(name = "is_featured", nullable = false)
    @Builder.Default
    private Boolean isFeatured = false;

    /** Position among featured courses, ascending; null sorts last. */
    @Column(name = "featured_order")
    private Short featuredOrder;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Syllabus week the course is in on {@code date}: week 1 until 6 days after the start, then +1 every 7 days; null without a start date. */
    public Short weekOn(LocalDate date) {
        if (startDate == null) return null;
        long days = ChronoUnit.DAYS.between(startDate, date);
        return (short) (Math.max(0, days) / 7 + 1);
    }
}
