package com.example.english_app.entity.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    /** Never serialized, even if a User ends up in a JSON response by mistake. */
    @JsonIgnore
    @Column(name = "password_hash", length = 255)
    private String password;

    @Column(name = "phone", length = 15)
    private String phone;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private Role role = Role.STUDENT;

    @Column(name = "avatar_url", length = 1000)
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 500)
    @Builder.Default
    private AuthProvider provider = AuthProvider.LOCAL;

    @Column(name = "provider_id")
    private String providerId;

    @Column(nullable = false, length = 10)
    @Builder.Default
    private String locale = "vi";

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    /**
     * Read-optimized onboarding summary returned by authentication APIs.
     * Detailed progress remains in student_onboarding.
     */
    @Column(name = "onboarding_completed", nullable = false)
    @Builder.Default
    private Boolean onboardingCompleted = false;

    @Column(name = "leaderboard_visible", nullable = false)
    @Builder.Default
    private Boolean leaderboardVisible = true;

    @Column(name = "leaderboard_notifications", nullable = false)
    @Builder.Default
    private Boolean leaderboardNotifications = true;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    /** Bumped on every password change; a token issued with an older version is rejected. */
    @Column(name = "token_version", nullable = false)
    @Builder.Default
    private Integer tokenVersion = 0;

    /** Invalidates every access and refresh token issued so far (password changed or reset). */
    public void revokeTokens() {
        tokenVersion = tokenVersion == null ? 1 : tokenVersion + 1;
    }

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
