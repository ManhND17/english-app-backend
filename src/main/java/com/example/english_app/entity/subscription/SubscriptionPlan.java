package com.example.english_app.entity.subscription;

import com.example.english_app.entity.enums.PlanName;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "subscription_plans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true)
    private PlanName name;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(name = "duration_days", nullable = false)
    private Integer durationDays;

    @Column(name = "ai_prompt_limit")
    private Integer aiPromptLimit;

    @Column(name = "custom_scenario_limit")
    private Integer customScenarioLimit;

    @Column(name = "custom_session_turn_limit")
    private Integer customSessionTurnLimit;

    /** AI tutor questions a day for a student on this plan; null = unlimited. */
    @Column(name = "tutor_daily_limit")
    private Integer tutorDailyLimit;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** Subscription product id in Google Play Console; null when the plan is not sold on Google Play. */
    @Column(name = "google_product_id", length = 100, unique = true)
    private String googleProductId;

    /** Auto-renewable subscription product id in App Store Connect; null when the plan is not sold on the App Store. */
    @Column(name = "apple_product_id", length = 100, unique = true)
    private String appleProductId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
