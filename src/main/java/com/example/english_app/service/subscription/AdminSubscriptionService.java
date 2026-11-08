package com.example.english_app.service.subscription;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.subscription.GrantSubscriptionRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.subscription.UserSubscription;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.PaymentTransactionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.EnrollmentLifecycleService;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The admin's view of learners' paid plans: the subscription list and counters, plans granted by hand, and
 * cancelling a plan that was not bought on a store.
 */
@Service
@RequiredArgsConstructor
public class AdminSubscriptionService {

    static final int ENDING_SOON_DAYS = 7;
    public static final Set<String> STATES = Set.of("ACTIVE", "EXPIRED", "CANCELLED", "PENDING_PAYMENT");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final UserSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final StoreSubscriptionRepository storeSubscriptionRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final UserRepository userRepository;
    private final NotificationOutboxService notificationOutboxService;
    private final EnrollmentLifecycleService enrollmentLifecycleService;

    @Transactional(readOnly = true)
    public PageResponse<AdminSubscriptionResponse> list(String keyword, PlanName plan, String state, Pageable pageable) {
        if (state != null && !STATES.contains(state)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Trạng thái không hợp lệ: " + state);
        }
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        LocalDateTime now = now();
        Page<UserSubscription> page = subscriptionRepository.searchForAdmin(
                keyword == null || keyword.isBlank() ? null : keyword.trim(), plan, state, now, newestFirst);
        List<Long> ids = page.getContent().stream().map(UserSubscription::getId).toList();
        Set<Long> fromStore = ids.isEmpty() ? Set.of()
                : new HashSet<>(storeSubscriptionRepository.findLinkedUserSubscriptionIds(ids));
        Set<Long> paid = ids.isEmpty() ? Set.of()
                : new HashSet<>(paymentTransactionRepository.findPaidSubscriptionIds(ids));
        return PageResponse.of(page.map(subscription -> toResponse(subscription, now,
                fromStore.contains(subscription.getId()) ? "GOOGLE_PLAY"
                        : paid.contains(subscription.getId()) ? "VNPAY" : "ADMIN")));
    }

    @Transactional(readOnly = true)
    public AdminSubscriptionSummaryResponse summary() {
        LocalDateTime now = now();
        Map<PlanName, Long> byPlan = new EnumMap<>(PlanName.class);
        for (PlanName plan : PlanName.values()) {
            if (plan != PlanName.BASIC) byPlan.put(plan, 0L);
        }
        subscriptionRepository.countActiveLearnersByPlan(now)
                .forEach(row -> byPlan.put(row.getPlan(), row.getTotal()));
        return new AdminSubscriptionSummaryResponse(
                subscriptionRepository.countActiveLearners(now),
                byPlan,
                subscriptionRepository.countEndingBetween(now, now.plusDays(ENDING_SOON_DAYS)),
                ENDING_SOON_DAYS,
                subscriptionRepository.countStartedSince(now.toLocalDate().withDayOfMonth(1).atStartOfDay()));
    }

    /**
     * Grants a paid plan to a learner. If they already hold that plan, the new period starts when the current one
     * ends, so granting extends it instead of overlapping.
     */
    @Transactional
    public AdminSubscriptionResponse grant(GrantSubscriptionRequest request) {
        if (request.plan() == PlanName.BASIC) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Gói Basic là gói miễn phí mặc định, không cần cấp");
        }
        User learner = userRepository.findById(request.userId())
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (learner.getRole() != Role.STUDENT || learner.getDeletedAt() != null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ cấp gói cho tài khoản học viên");
        }
        SubscriptionPlan plan = planRepository.findByName(request.plan())
                .orElseThrow(() -> new AppException(ErrorCode.PLAN_NOT_FOUND));
        int days = request.durationDays() != null ? request.durationDays() : plan.getDurationDays();

        LocalDateTime now = now();
        LocalDateTime currentEnd = subscriptionRepository.findLatestActiveEnd(learner.getId(), plan.getName(), now);
        LocalDateTime start = currentEnd != null ? currentEnd : now;
        UserSubscription saved = subscriptionRepository.save(UserSubscription.builder()
                .user(learner)
                .plan(plan)
                .startDate(start)
                .endDate(start.plusDays(days))
                .status(SubscriptionStatus.ACTIVE)
                .build());

        notificationOutboxService.enqueue(learner.getId(), NotificationType.SYSTEM,
                "Bạn được cấp gói " + label(plan.getName()),
                "Gói " + label(plan.getName()) + " có hiệu lực đến " + saved.getEndDate().format(DAY) + ".",
                "subscription-granted:" + saved.getId(), NotificationOutboxService.target("SUBSCRIPTION"));
        enrollmentLifecycleService.notifyAdminsPlanActivated(
                learner, plan.getName(), "admin:" + saved.getId());
        return toResponse(saved, now, "ADMIN");
    }

    /**
     * Ends a running plan now. A store purchase is refused: Google would keep renewing and charging it, so the learner
     * cancels it on Google Play (which then reaches us as a store notification).
     */
    @Transactional
    public AdminSubscriptionResponse cancel(Long id) {
        UserSubscription subscription = subscriptionRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.SUBSCRIPTION_NOT_FOUND));
        if (storeSubscriptionRepository.existsByUserSubscriptionId(id)) {
            throw new AppException(ErrorCode.SUBSCRIPTION_MANAGED_BY_STORE);
        }
        LocalDateTime now = now();
        if (!"ACTIVE".equals(state(subscription, now))) {
            throw new AppException(ErrorCode.SUBSCRIPTION_NOT_ACTIVE);
        }
        subscription.setStatus(SubscriptionStatus.CANCELLED);
        subscription.setEndDate(now);

        notificationOutboxService.enqueue(subscription.getUser().getId(), NotificationType.SYSTEM,
                "Gói " + label(subscription.getPlan().getName()) + " đã kết thúc",
                "Quản trị viên đã kết thúc gói " + label(subscription.getPlan().getName())
                        + " của bạn. Liên hệ hỗ trợ nếu có thắc mắc.",
                "subscription-cancelled:" + id, NotificationOutboxService.target("SUBSCRIPTION"));
        enrollmentLifecycleService.cancelIneligiblePendingForStudent(subscription.getUser().getId());
        return toResponse(subscription, now, paymentTransactionRepository.findPaidSubscriptionIds(List.of(id)).isEmpty()
                ? "ADMIN" : "VNPAY");
    }

    /** ACTIVE only while running; an ACTIVE row past its end date is EXPIRED (no job rewrites those). */
    static String state(UserSubscription subscription, LocalDateTime now) {
        if (subscription.getStatus() == SubscriptionStatus.ACTIVE) {
            return subscription.getEndDate() != null && subscription.getEndDate().isAfter(now) ? "ACTIVE" : "EXPIRED";
        }
        return subscription.getStatus().name();
    }

    private static AdminSubscriptionResponse toResponse(UserSubscription subscription, LocalDateTime now, String source) {
        User user = subscription.getUser();
        return AdminSubscriptionResponse.builder()
                .id(subscription.getId())
                .user(new AdminSubscriptionResponse.Learner(user.getId(), user.getFullName(), user.getEmail(),
                        user.getAvatarUrl()))
                .plan(subscription.getPlan().getName())
                .planPrice(subscription.getPlan().getPrice())
                .state(state(subscription, now))
                .source(source)
                .startDate(subscription.getStartDate())
                .endDate(subscription.getEndDate())
                .createdAt(subscription.getCreatedAt())
                .build();
    }

    private static String label(PlanName plan) {
        return plan == PlanName.PRO_MAX ? "Pro Max" : plan == PlanName.PREMIUM ? "Premium" : "Basic";
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(AppTimeZone.ZONE);
    }
}
