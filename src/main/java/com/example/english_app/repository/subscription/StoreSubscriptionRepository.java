package com.example.english_app.repository.subscription;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.subscription.StoreSubscription;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface StoreSubscriptionRepository extends JpaRepository<StoreSubscription, Long> {

    Optional<StoreSubscription> findByStoreAndStoreReference(BillingStore store, String storeReference);

    List<StoreSubscription> findByUserIdAndStoreAndAutoRenewingTrueAndStateIn(
            Long userId, BillingStore store, Collection<StoreSubscriptionState> states);

    boolean existsByUserId(Long userId);

    boolean existsByUserSubscriptionId(Long userSubscriptionId);

    /** Of these entitlements, those granted by a store purchase. */
    @Query("SELECT DISTINCT s.userSubscription.id FROM StoreSubscription s WHERE s.userSubscription.id IN :ids")
    List<Long> findLinkedUserSubscriptionIds(@Param("ids") Collection<Long> userSubscriptionIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StoreSubscription s WHERE s.store = :store AND s.storeReference = :reference")
    Optional<StoreSubscription> findByStoreAndStoreReferenceForUpdate(
            @Param("store") BillingStore store, @Param("reference") String storeReference);

    /** Subscriptions whose state may change soon, or that still need an acknowledgement. */
    @Query("SELECT s.user.id AS userId, s.storeReference AS storeReference FROM StoreSubscription s " +
            "WHERE s.store = :store AND s.state IN :states " +
            "AND (s.expiresAt IS NULL OR s.expiresAt < :expiringBefore OR s.acknowledged = false)")
    List<ReconcileTarget> findForReconcile(@Param("store") BillingStore store,
                                           @Param("states") Collection<StoreSubscriptionState> states,
                                           @Param("expiringBefore") LocalDateTime expiringBefore);

    interface ReconcileTarget {
        Long getUserId();

        String getStoreReference();
    }
}
