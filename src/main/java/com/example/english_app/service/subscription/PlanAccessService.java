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
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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

    /** Course plans the user can attend right now: every plan their current plan covers, BASIC at least. */
    @Transactional(readOnly = true)
    public List<PlanName> attendablePlans(Long userId) {
        PlanName current = currentPlan(userId);
        return Arrays.stream(PlanName.values()).filter(current::covers).toList();
    }

    /** The current plan of each user in one query; a user without a running subscription holds BASIC. */
    @Transactional(readOnly = true)
    public Map<Long, PlanName> currentPlans(Collection<Long> userIds) {
        Map<Long, PlanName> plans = new HashMap<>();
        userIds.forEach(id -> plans.put(id, PlanName.BASIC));
        if (!userIds.isEmpty()) {
            userSubscriptionRepository.findActivePlans(userIds, SubscriptionStatus.ACTIVE, LocalDateTime.now())
                    .forEach(row -> plans.merge(row.userId(), row.plan(), (a, b) -> a.covers(b) ? a : b));
        }
        return plans;
    }

    /** Of these users, those whose current plan covers a course requiring {@code required}, in one query. */
    @Transactional(readOnly = true)
    public Set<Long> canAttend(Collection<Long> userIds, PlanName required) {
        if (required == PlanName.BASIC) {
            return new HashSet<>(userIds);
        }
        return currentPlans(userIds).entrySet().stream()
                .filter(entry -> entry.getValue().covers(required))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /** Plans whose holders may use something requiring {@code required}: that plan and every higher one. */
    public static List<PlanName> plansCovering(PlanName required) {
        return Arrays.stream(PlanName.values()).filter(plan -> plan.covers(required)).toList();
    }
}
