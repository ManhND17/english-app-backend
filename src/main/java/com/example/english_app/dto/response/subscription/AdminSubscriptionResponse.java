package com.example.english_app.dto.response.subscription;

import com.example.english_app.entity.enums.PlanName;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One subscription in the admin list.
 *
 * @param state  what it means today: ACTIVE (running), EXPIRED (ended), CANCELLED or PENDING_PAYMENT
 * @param source who granted it: GOOGLE_PLAY (store purchase), VNPAY (payment) or ADMIN (granted by hand)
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
        LocalDateTime createdAt) {

    public record Learner(Long id, String fullName, String email, String avatarUrl) {
    }
}
