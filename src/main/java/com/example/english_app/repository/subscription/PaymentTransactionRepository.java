package com.example.english_app.repository.subscription;

import java.util.List;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.example.english_app.entity.subscription.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    Optional<PaymentTransaction> findByVnpTxnRef(String vnpTxnRef);

    boolean existsByUserId(Long userId);

    /** Of these subscriptions, those paid with VNPay (they have a payment transaction). */
    @Query("SELECT DISTINCT t.subscription.id FROM PaymentTransaction t WHERE t.subscription.id IN :ids")
    List<Long> findPaidSubscriptionIds(@Param("ids") Collection<Long> subscriptionIds);
}

