package com.example.english_app.repository.subscription;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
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

    /** Verified test access only. Never create a production entitlement or order for a sandbox purchase. */
    @Query("SELECT DISTINCT s.plan.name FROM StoreSubscription s WHERE s.user.id = :userId "
            + "AND s.store = com.example.english_app.entity.enums.BillingStore.APPLE "
            + "AND s.environment = com.example.english_app.entity.enums.StoreEnvironment.SANDBOX "
            + "AND s.acknowledged = true AND s.expiresAt > :now AND s.state IN :states")
    List<PlanName> findAppleTestPlans(@Param("userId") Long userId, @Param("now") LocalDateTime now,
                                      @Param("states") Collection<StoreSubscriptionState> states);

    boolean existsByUserSubscriptionId(Long userSubscriptionId);

    /** The store side of an entitlement in the admin list. */
    record ListInfo(Long userSubscriptionId, BillingStore store, Boolean autoRenewing, StoreSubscriptionState state,
                    StoreEnvironment environment) {
    }

    /** Of these entitlements, those granted by a store purchase. */
    @Query("SELECT new com.example.english_app.repository.subscription.StoreSubscriptionRepository$ListInfo("
            + "s.userSubscription.id, s.store, s.autoRenewing, s.state, s.environment) FROM StoreSubscription s "
            + "WHERE s.userSubscription.id IN :ids")
    List<ListInfo> findListInfo(@Param("ids") Collection<Long> userSubscriptionIds);

    /**
     * One store purchase for the admin's statistics. {@code startDate}/{@code endDate} are its entitlement's period:
     * the end moves with every renewal and is cut short by a refund or a plan change.
     */
    record InsightRow(Long id, Long userId, PlanName plan, StoreSubscriptionState state, Boolean autoRenewing,
                      Boolean acknowledged, LocalDateTime expiresAt, LocalDateTime startDate, LocalDateTime endDate,
                      LocalDateTime createdAt) {
    }

    /** Every purchase that was paid at least once (not one still waiting for payment). */
    @Query("SELECT new com.example.english_app.repository.subscription.StoreSubscriptionRepository$InsightRow("
            + "s.id, s.user.id, s.plan.name, s.state, s.autoRenewing, s.acknowledged, s.expiresAt, "
            + "us.startDate, us.endDate, s.createdAt) FROM StoreSubscription s LEFT JOIN s.userSubscription us "
            + "WHERE s.environment IN :environments "
            + "AND s.state <> com.example.english_app.entity.enums.StoreSubscriptionState.PENDING")
    List<InsightRow> findForInsights(@Param("environments") Collection<StoreEnvironment> environments);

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
