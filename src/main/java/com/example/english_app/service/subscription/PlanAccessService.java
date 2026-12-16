package com.example.english_app.service.subscription;

import com.example.english_app.config.AppStoreProperties;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
    private final StoreSubscriptionRepository storeSubscriptions;
    private final AppStoreProperties appStore;
    private static final List<StoreSubscriptionState> ENTITLED_STATES = Arrays.stream(StoreSubscriptionState.values())
            .filter(StoreSubscriptionState::grantsAccess).toList();

    /** Highest plan among the user's active, unexpired subscriptions; BASIC when there is none. */
    @Transactional(readOnly = true)
    public PlanName currentPlan(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        PlanName paid = userSubscriptionRepository
                .findActivePlanNames(userId, SubscriptionStatus.ACTIVE, now).stream()
                .max(Comparator.naturalOrder())
                .orElse(PlanName.BASIC);
        if (paid == PlanName.PRO_MAX || !isAppleTestRequest(userId)) {
            return paid;
        }
        return storeSubscriptions.findAppleTestPlans(userId, now, ENTITLED_STATES).stream()
                .reduce(paid, (a, b) -> a.covers(b) ? a : b);
    }

    // The client can request the test environment, never a plan. Check the signed-in owner
    // and the server-verified Apple record on every request, excluding jobs and bulk access.
    private boolean isAppleTestRequest(Long userId) {
        if (!appStore.isEnabled() || !appStore.isAllowSandbox()
                || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)
                || !"SANDBOX".equals(attributes.getRequest().getHeader("X-NexLingo-Apple-Environment"))) {
            return false;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Jwt jwt
                && jwt.getClaim("userId") instanceof Number id && Long.valueOf(id.longValue()).equals(userId);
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
