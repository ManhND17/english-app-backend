package com.example.english_app.entity.subscription;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** A subscription bought through an app store, mirrored from the store's own record. */
@Entity
@Table(name = "store_subscriptions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_store_subscription", columnNames = {"store", "store_reference"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoreSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id", nullable = false)
    private SubscriptionPlan plan;

    /** Entitlement row driven by this store subscription; updated in place on every renewal. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_subscription_id")
    private UserSubscription userSubscription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BillingStore store;

    @Column(name = "product_id", nullable = false, length = 100)
    private String productId;

    /** Google: purchaseToken. Apple: originalTransactionId. */
    @Column(name = "store_reference", nullable = false, length = 500)
    private String storeReference;

    @Column(name = "latest_order_id", length = 100)
    private String latestOrderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StoreSubscriptionState state;

    @Column(name = "auto_renewing", nullable = false)
    @Builder.Default
    private Boolean autoRenewing = true;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StoreEnvironment environment;

    @Column(nullable = false)
    @Builder.Default
    private Boolean acknowledged = false;

    /** Latest response from the store, kept for support and audits. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", columnDefinition = "jsonb")
    private JsonNode rawPayload;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
