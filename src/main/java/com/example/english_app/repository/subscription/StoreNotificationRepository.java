package com.example.english_app.repository.subscription;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.subscription.StoreNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StoreNotificationRepository extends JpaRepository<StoreNotification, Long> {
    boolean existsByStoreAndMessageId(BillingStore store, String messageId);
}
