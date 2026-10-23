package com.example.english_app.repository.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.UserSubscription;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {

    /** Plans of the user's subscriptions in this status that have not ended yet. */
    @Query("SELECT DISTINCT us.plan.name FROM UserSubscription us " +
            "WHERE us.user.id = :userId AND us.status = :status AND us.endDate > :now")
    List<PlanName> findActivePlanNames(@Param("userId") Long userId,
                                       @Param("status") SubscriptionStatus status,
                                       @Param("now") LocalDateTime now);

    /** One user's plan from one of their subscriptions. */
    record UserPlan(Long userId, PlanName plan) {
    }

    /** Same, for many users at once: one row per (user, plan) still running. */
    @Query("SELECT DISTINCT new com.example.english_app.repository.subscription.UserSubscriptionRepository$UserPlan("
            + "us.user.id, us.plan.name) FROM UserSubscription us "
            + "WHERE us.user.id IN :userIds AND us.status = :status AND us.endDate > :now")
    List<UserPlan> findActivePlans(@Param("userIds") java.util.Collection<Long> userIds,
                                   @Param("status") SubscriptionStatus status,
                                   @Param("now") LocalDateTime now);
}

