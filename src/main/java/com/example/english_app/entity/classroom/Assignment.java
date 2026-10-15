package com.example.english_app.entity.classroom;

import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.List;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "assignments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "module_type", nullable = false)
    private ModuleType moduleType;

    @Column(name = "ref_id", nullable = false)
    private Long refId;

    @Column(name = "deadline_at")
    private LocalDateTime deadlineAt;

    /** VOCABULARY only: the words fixed when the assignment was given; null for other module types. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vocabulary_ids", columnDefinition = "jsonb")
    private List<Long> vocabularyIds;

    /** When the assignment was given or its content last changed; rounds completed before it do not count. */
    @Column(name = "content_updated_at", nullable = false)
    private LocalDateTime contentUpdatedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
