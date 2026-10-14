package com.example.english_app.entity.subscription;

import com.example.english_app.entity.enums.BillingStore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** A store notification that has been processed, so redeliveries are skipped. */
@Entity
@Table(name = "store_notifications", uniqueConstraints = {
        @UniqueConstraint(name = "uk_store_notification", columnNames = {"store", "message_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoreNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BillingStore store;

    @Column(name = "message_id", nullable = false, length = 200)
    private String messageId;

    @CreationTimestamp
    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;
}
