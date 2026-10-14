package com.example.english_app.service.subscription;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Which plan tier a user holds right now, whatever channel (VNPay, Google Play) sold it. */
@Service
@RequiredArgsConstructor
public class PlanAccessService {

    private final UserSubscriptionRepository userSubscriptionRepository;

    /** Highest plan among the user's active, unexpired subscriptions; BASIC when there is none. */
    @Transactional(readOnly = true)
    public PlanName currentPlan(Long userId) {
        return userSubscriptionRepository
                .findActivePlanNames(userId, SubscriptionStatus.ACTIVE, LocalDateTime.now()).stream()
                .max(Comparator.naturalOrder())
                .orElse(PlanName.BASIC);
    }

    /** Whether the user's current plan covers a course requiring {@code required}; BASIC needs no lookup. */
    @Transactional(readOnly = true)
    public boolean canAttend(Long userId, PlanName required) {
        return required == PlanName.BASIC || currentPlan(userId).covers(required);
    }

    /** Plans whose holders may use something requiring {@code required}: that plan and every higher one. */
    public static List<PlanName> plansCovering(PlanName required) {
        return Arrays.stream(PlanName.values()).filter(plan -> plan.covers(required)).toList();
    }
}
