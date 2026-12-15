package com.example.english_app.repository.subscription;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.UserSubscription;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {

    boolean existsByPlanId(Long planId);

    String ADMIN_FILTER = "WHERE (:plan IS NULL OR p.name = :plan) "
            + "AND (:keyword IS NULL OR LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) "
            + "OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) "
            + "AND (:state IS NULL "
            + "OR (:state = 'ACTIVE' AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE AND us.endDate > :now) "
            + "OR (:state = 'EXPIRED' AND (us.status = com.example.english_app.entity.enums.SubscriptionStatus.EXPIRED "
            + "    OR (us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE AND us.endDate <= :now))) "
            + "OR (:state = 'CANCELLED' AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.CANCELLED) "
            + "OR (:state = 'PENDING_PAYMENT' AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.PENDING_PAYMENT)) "
            + "AND us.startDate >= :from AND us.startDate < :to "
            + "AND (:includeSandbox = true OR NOT EXISTS (SELECT s.id FROM StoreSubscription s "
            + "    WHERE s.userSubscription = us "
            + "    AND s.environment = com.example.english_app.entity.enums.StoreEnvironment.SANDBOX)) "
            + "AND (:flag IS NULL "
            + "OR (:flag = 'NO_RENEW' AND us.endDate > :now AND EXISTS (SELECT s.id FROM StoreSubscription s "
            + "    WHERE s.userSubscription = us AND s.autoRenewing = false AND s.state IN ("
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.ACTIVE, "
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.IN_GRACE_PERIOD, "
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.CANCELED))) "
            + "OR (:flag = 'PAYMENT_ISSUE' AND EXISTS (SELECT s.id FROM StoreSubscription s "
            + "    WHERE s.userSubscription = us AND s.state IN ("
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.IN_GRACE_PERIOD, "
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.ON_HOLD))) "
            + "OR (:flag = 'UNACKNOWLEDGED' AND EXISTS (SELECT s.id FROM StoreSubscription s "
            + "    WHERE s.userSubscription = us AND s.acknowledged = false AND s.state IN ("
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.ACTIVE, "
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.IN_GRACE_PERIOD, "
            + "    com.example.english_app.entity.enums.StoreSubscriptionState.CANCELED))) "
            + "OR (:flag = 'ADMIN_ENDING' "
            + "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE "
            + "    AND us.endDate > :now AND us.endDate <= :endingBefore "
            + "    AND NOT EXISTS (SELECT s.id FROM StoreSubscription s WHERE s.userSubscription = us) "
            + "    AND NOT EXISTS (SELECT p.id FROM PaymentTransaction p WHERE p.subscription = us "
            + "        AND p.status = com.example.english_app.entity.enums.PaymentStatus.SUCCESS)) "
            + "OR (:flag = 'INACTIVE' "
            + "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE "
            + "    AND us.endDate > :now "
            + "    AND EXISTS (SELECT s.id FROM StoreSubscription s WHERE s.userSubscription = us) "
            + "    AND NOT EXISTS (SELECT a.id FROM StudentDailyActivity a WHERE a.studentId = u.id "
            + "        AND a.activityCount > 0 AND a.activityDate >= :activeSince)))";

    /**
     * Subscriptions for the admin list, newest first. {@code state} is what the subscription means today: ACTIVE =
     * running (ACTIVE and not ended), EXPIRED = ended (EXPIRED, or ACTIVE past its end date), else the stored status.
     */
    @Query(value = "SELECT us FROM UserSubscription us JOIN FETCH us.user u JOIN FETCH us.plan p " + ADMIN_FILTER,
            countQuery = "SELECT COUNT(us) FROM UserSubscription us JOIN us.user u JOIN us.plan p " + ADMIN_FILTER)
    Page<UserSubscription> searchForAdmin(@Param("keyword") String keyword, @Param("plan") PlanName plan,
                                          @Param("state") String state, @Param("now") LocalDateTime now,
                                          @Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                          @Param("includeSandbox") boolean includeSandbox,
                                          @Param("flag") String flag,
                                          @Param("endingBefore") LocalDateTime endingBefore,
                                          @Param("activeSince") LocalDate activeSince,
                                          Pageable pageable);

    /** A plan granted by hand: neither a store purchase nor an online payment (paid or abandoned). */
    record GrantRow(Long id, Long userId, PlanName plan, LocalDateTime startDate, LocalDateTime endDate,
                    SubscriptionStatus status, LocalDateTime createdAt) {
    }

    @Query("SELECT new com.example.english_app.repository.subscription.UserSubscriptionRepository$GrantRow("
            + "us.id, us.user.id, us.plan.name, us.startDate, us.endDate, us.status, us.createdAt) "
            + "FROM UserSubscription us "
            + "WHERE us.status <> com.example.english_app.entity.enums.SubscriptionStatus.PENDING_PAYMENT "
            + "AND NOT EXISTS (SELECT s.id FROM StoreSubscription s WHERE s.userSubscription = us) "
            + "AND NOT EXISTS (SELECT p.id FROM PaymentTransaction p WHERE p.subscription = us "
            + "    AND p.status = com.example.english_app.entity.enums.PaymentStatus.SUCCESS)")
    List<GrantRow> findAdminGrants();



    /** Learners holding each paid plan right now (a learner with two running subscriptions counts once per plan). */
    @Query("SELECT us.plan.name AS plan, COUNT(DISTINCT us.user.id) AS total FROM UserSubscription us "
            + "WHERE us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE AND us.endDate > :now "
            + "GROUP BY us.plan.name")
    List<PlanCount> countActiveLearnersByPlan(@Param("now") LocalDateTime now);

    interface PlanCount {
        PlanName getPlan();

        Long getTotal();
    }

    @Query("SELECT COUNT(DISTINCT us.user.id) FROM UserSubscription us "
            + "WHERE us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE AND us.endDate > :now")
    long countActiveLearners(@Param("now") LocalDateTime now);

    /** Running subscriptions ending in [now, until). */
    @Query("SELECT COUNT(us) FROM UserSubscription us "
            + "WHERE us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE "
            + "AND us.endDate > :now AND us.endDate <= :until")
    long countEndingBetween(@Param("now") LocalDateTime now, @Param("until") LocalDateTime until);

    /** Subscriptions that started in [from, now] and were really taken (not an abandoned payment). */
    @Query("SELECT COUNT(us) FROM UserSubscription us WHERE us.startDate >= :from "
            + "AND us.status <> com.example.english_app.entity.enums.SubscriptionStatus.PENDING_PAYMENT")
    long countStartedSince(@Param("from") LocalDateTime from);

    /** The latest end of a learner's running subscription of this plan, to extend it rather than overlap it. */
    @Query("SELECT MAX(us.endDate) FROM UserSubscription us WHERE us.user.id = :userId AND us.plan.name = :plan "
            + "AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE AND us.endDate > :now")
    LocalDateTime findLatestActiveEnd(@Param("userId") Long userId, @Param("plan") PlanName plan,
                                      @Param("now") LocalDateTime now);

    /** Whether the user ever really took one of these plans (any status except an abandoned payment). */
    @Query("SELECT COUNT(us) > 0 FROM UserSubscription us WHERE us.user.id = :userId AND us.plan.name IN :plans "
            + "AND us.status <> com.example.english_app.entity.enums.SubscriptionStatus.PENDING_PAYMENT")
    boolean existsTakenWithPlans(@Param("userId") Long userId, @Param("plans") Collection<PlanName> plans);

    // Older builds mirrored Apple test subscriptions into user_subscriptions.
    String EXCLUDE_APPLE_SANDBOX = " AND NOT EXISTS (SELECT s.id FROM StoreSubscription s "
            + "WHERE s.userSubscription = us AND s.store = com.example.english_app.entity.enums.BillingStore.APPLE "
            + "AND s.environment = com.example.english_app.entity.enums.StoreEnvironment.SANDBOX)";

    /** Plans of the user's subscriptions in this status that have not ended yet. */
    @Query("SELECT DISTINCT us.plan.name FROM UserSubscription us " +
            "WHERE us.user.id = :userId AND us.status = :status AND us.endDate > :now" + EXCLUDE_APPLE_SANDBOX)
    List<PlanName> findActivePlanNames(@Param("userId") Long userId,
                                       @Param("status") SubscriptionStatus status,
                                       @Param("now") LocalDateTime now);

    /** One user's plan from one of their subscriptions. */
    record UserPlan(Long userId, PlanName plan) {
    }

    /** Same, for many users at once: one row per (user, plan) still running. */
    @Query("SELECT DISTINCT new com.example.english_app.repository.subscription.UserSubscriptionRepository$UserPlan("
            + "us.user.id, us.plan.name) FROM UserSubscription us "
            + "WHERE us.user.id IN :userIds AND us.status = :status AND us.endDate > :now" + EXCLUDE_APPLE_SANDBOX)
    List<UserPlan> findActivePlans(@Param("userIds") java.util.Collection<Long> userIds,
                                   @Param("status") SubscriptionStatus status,
                                   @Param("now") LocalDateTime now);
}

