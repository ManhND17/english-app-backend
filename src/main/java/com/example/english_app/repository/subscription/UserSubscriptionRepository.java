package com.example.english_app.repository.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.UserSubscription;
import com.example.english_app.entity.user.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {

    // Tìm gói cước đang active và chưa bị hết hạn
    Optional<UserSubscription> findFirstByUserAndStatusAndEndDateAfterOrderByEndDateDesc(
            User user,
            SubscriptionStatus status,
            LocalDateTime currentDate);

    /** Plans of the user's subscriptions in this status that have not ended yet. */
    @Query("SELECT DISTINCT us.plan.name FROM UserSubscription us " +
            "WHERE us.user.id = :userId AND us.status = :status AND us.endDate > :now")
    List<PlanName> findActivePlanNames(@Param("userId") Long userId,
                                       @Param("status") SubscriptionStatus status,
                                       @Param("now") LocalDateTime now);
}

