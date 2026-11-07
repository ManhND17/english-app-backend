package com.example.english_app.entity.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * A reading, listening or grammar exercise; one row per version. A published exercise is never edited: the admin
 * edits a new DRAFT version ({@code previousVersion} points back), and publishing it archives the old one.
 * Which content column is used depends on the skill:
 * reading: {@code passage} (the text); grammar: {@code passage} (rule reminder);
 * listening: {@code transcript} (script, returned only after submitting) and {@code audioUrl}.
 */
@Entity
@Table(name = "skill_exercises")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillExercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PracticeSkill skill;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_level", nullable = false, length = 2)
    private CefrLevel cefrLevel;

    /** Reading and listening only. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id")
    private Topic topic;

    /** Grammar only. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grammar_point_id")
    private GrammarPoint grammarPoint;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String passage;

    @Column(columnDefinition = "TEXT")
    private String transcript;

    @Column(name = "audio_url", length = 500)
    private String audioUrl;

    @Column(name = "audio_duration_s")
    private Short audioDurationSeconds;

    @Column(name = "estimated_minutes", nullable = false)
    @Builder.Default
    private Short estimatedMinutes = 5;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private ExerciseStatus status = ExerciseStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_scope", nullable = false, length = 20)
    @Builder.Default
    private ContentScope contentScope = ContentScope.SYSTEM;

    @Column(nullable = false)
    @Builder.Default
    private Short version = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_version_id")
    private SkillExercise previousVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ExerciseOrigin origin;

    /** Admin who created it; null once that account is deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    /** Admin who approved this exact version for publication. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "published_by")
    private User publishedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    /** Prevents two Admin editors from silently overwriting the same draft. */
    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
