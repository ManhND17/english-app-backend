package com.example.english_app.entity.speaking;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.vocabulary.Topic;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "speaking_scenarios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SpeakingScenario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "title_vi", nullable = false, length = 200)
    private String titleVi;

    @Column(name = "title_en", nullable = false, length = 200)
    private String titleEn;

    @Column(name = "context_description", nullable = false, columnDefinition = "TEXT")
    private String contextDescription;

    @Column(name = "ai_role_name", nullable = false, length = 100)
    private String aiRoleName;

    @Column(name = "ai_role_avatar_url", length = 500)
    private String aiRoleAvatarUrl;

    @Column(name = "ai_system_prompt", nullable = false, columnDefinition = "TEXT")
    private String aiSystemPrompt;

    @Column(name = "goal_description", nullable = false, columnDefinition = "TEXT")
    private String goalDescription;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "hint_phrases_json", columnDefinition = "jsonb")
    private String hintPhrasesJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_level", nullable = false)
    private CefrLevel cefrLevel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id")
    private Topic topic;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_scope", nullable = false, length = 20)
    @Builder.Default
    private ContentScope contentScope = ContentScope.SYSTEM;

    /** Learner who created this private scenario; {@code null} for system scenarios. */
    @Column(name = "owner_id")
    private Long ownerId;

    /** Teacher or admin who created this system scenario; {@code null} for older rows, which only admins may change. */
    @Column(name = "created_by")
    private Long createdById;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public boolean isCustom() {
        return ownerId != null;
    }

    /** System scenarios are open to everyone; a private one only to its owner, until it is deleted. */
    public boolean usableBy(Long userId) {
        return deletedAt == null && (ownerId == null || ownerId.equals(userId));
    }
}
