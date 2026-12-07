package com.example.english_app.repository.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreOrderKind;
import com.example.english_app.entity.enums.StoreOrderOfferType;
import com.example.english_app.entity.subscription.StoreOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface StoreOrderRepository extends JpaRepository<StoreOrder, Long> {

    boolean existsByOrderId(String orderId);

    Optional<StoreOrder> findTopByStoreSubscriptionIdOrderByPurchasedAtDescIdDesc(Long storeSubscriptionId);

    record OrderRow(Long userId, PlanName plan, StoreOrderKind kind, BigDecimal amount, LocalDateTime purchasedAt,
                    LocalDateTime refundedAt) {
    }

    record LatestOffer(Long userSubscriptionId, StoreOrderOfferType offerType) {
    }

    /** Latest order's offer type first, per user subscription, for the admin list. */
    @Query("SELECT new com.example.english_app.repository.subscription.StoreOrderRepository$LatestOffer("
            + "o.storeSubscription.userSubscription.id, o.offerType) FROM StoreOrder o "
            + "WHERE o.storeSubscription.userSubscription.id IN :ids "
            + "ORDER BY o.purchasedAt DESC, o.id DESC")
    List<LatestOffer> findOffersByUserSubscriptionIds(@Param("ids") Collection<Long> userSubscriptionIds);

    /** Orders paid or refunded since {@code since}, in these environments. */
    @Query("SELECT new com.example.english_app.repository.subscription.StoreOrderRepository$OrderRow("
            + "o.user.id, o.plan.name, o.kind, o.amount, o.purchasedAt, o.refundedAt) FROM StoreOrder o "
            + "WHERE o.environment IN :environments AND (o.purchasedAt >= :since OR o.refundedAt >= :since)")
    List<OrderRow> findForInsights(@Param("environments") Collection<StoreEnvironment> environments,
                                   @Param("since") LocalDateTime since);
}
