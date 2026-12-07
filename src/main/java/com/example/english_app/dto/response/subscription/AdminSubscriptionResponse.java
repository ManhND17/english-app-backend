package com.example.english_app.dto.response.subscription;

import com.example.english_app.entity.enums.PlanName;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One subscription in the admin list.
 *
 * @param state  what it means today: ACTIVE (running), EXPIRED (ended), CANCELLED or PENDING_PAYMENT
 * @param source       who granted it: GOOGLE_PLAY or APPLE (store purchase), VNPAY (older online payment) or ADMIN
 * @param autoRenewing store purchases only: whether the store will renew it; null for other sources
 * @param storeState   store purchases only: the store's own state, e.g. IN_GRACE_PERIOD when a renewal payment failed
 * @param offerType    store purchases only: REGULAR, PROMO_CODE, FREE_TRIAL or DISCOUNT_OFFER; null for other sources
 * @param sandbox      a license-tester purchase that was not charged
 * @param lastActiveOn the learner's last day of study, null if never
 */
@Builder
public record AdminSubscriptionResponse(
        Long id,
        Learner user,
        PlanName plan,
        BigDecimal planPrice,
        String state,
        String source,
        LocalDateTime startDate,
        LocalDateTime endDate,
        LocalDateTime createdAt,
        Boolean autoRenewing,
        String storeState,
        String offerType,
        boolean sandbox,
        LocalDate lastActiveOn) {

    public record Learner(Long id, String fullName, String email, String avatarUrl) {
    }
}
