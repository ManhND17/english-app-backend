package com.example.english_app.service.subscription;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.subscription.GrantSubscriptionRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreOrderOfferType;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.entity.subscription.UserSubscription;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.subscription.PaymentTransactionRepository;
import com.example.english_app.repository.subscription.StoreOrderRepository;
import com.example.english_app.repository.subscription.StoreOrderRepository.LatestOffer;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository.ListInfo;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.admin.AdminAuditService;
import com.example.english_app.service.course.EnrollmentLifecycleService;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The admin's view of learners' paid plans: the subscription list and counters, plans granted by hand, and
 * cancelling a plan that was not bought on a store.
 */
@Service
@RequiredArgsConstructor
public class AdminSubscriptionService {

    static final int ENDING_SOON_DAYS = 7;
    /** A paying learner with no study for this many days is worth a reminder. */
    static final int INACTIVE_DAYS = 7;
    public static final Set<String> STATES = Set.of("ACTIVE", "EXPIRED", "CANCELLED", "PENDING_PAYMENT");
    /** Quick filters behind the admin's "to do" counters; see {@link UserSubscriptionRepository#ADMIN_FILTER}. */
    public static final Set<String> FLAGS = Set.of("NO_RENEW", "PAYMENT_ISSUE", "UNACKNOWLEDGED", "ADMIN_ENDING",
            "INACTIVE");
    private static final LocalDateTime NO_START = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime NO_END = LocalDateTime.of(9999, 1, 1, 0, 0);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final UserSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final StoreSubscriptionRepository storeSubscriptionRepository;
    private final StoreOrderRepository storeOrderRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final UserRepository userRepository;
    private final StudentDailyActivityRepository activityRepository;
    private final NotificationOutboxService notificationOutboxService;
    private final EnrollmentLifecycleService enrollmentLifecycleService;
    private final AdminAuditService adminAuditService;

    /**
     * The admin list's filters.
     *
     * @param from           first day a listed subscription may start, null = no limit
     * @param to             last day a listed subscription may start, null = no limit
     * @param flag           one of {@link #FLAGS}, null = no quick filter
     * @param includeSandbox also list license-tester purchases
     */
    public record Filter(String keyword, PlanName plan, String state, LocalDate from, LocalDate to, String flag,
                         boolean includeSandbox) {
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminSubscriptionResponse> list(Filter filter, Pageable pageable) {
        if (filter.state() != null && !STATES.contains(filter.state())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Trạng thái không hợp lệ: " + filter.state());
        }
        if (filter.flag() != null && !FLAGS.contains(filter.flag())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bộ lọc không hợp lệ: " + filter.flag());
        }
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày bắt đầu phải trước ngày kết thúc");
        }
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        LocalDateTime now = now();
        String keyword = filter.keyword() == null || filter.keyword().isBlank() ? null : filter.keyword().trim();
        Page<UserSubscription> page = subscriptionRepository.searchForAdmin(keyword, filter.plan(), filter.state(), now,
                filter.from() != null ? filter.from().atStartOfDay() : NO_START,
                filter.to() != null ? filter.to().plusDays(1).atStartOfDay() : NO_END,
                filter.includeSandbox(), filter.flag(), now.plusDays(ENDING_SOON_DAYS),
                now.toLocalDate().minusDays(INACTIVE_DAYS - 1L), newestFirst);

        List<Long> ids = page.getContent().stream().map(UserSubscription::getId).toList();
        Map<Long, ListInfo> fromStore = ids.isEmpty() ? Map.of()
                : storeSubscriptionRepository.findListInfo(ids).stream()
                        .collect(Collectors.toMap(ListInfo::userSubscriptionId, Function.identity(), (a, b) -> a));
        Map<Long, StoreOrderOfferType> offers = fromStore.isEmpty() ? Map.of()
                : storeOrderRepository.findOffersByUserSubscriptionIds(fromStore.keySet()).stream()
                        .collect(Collectors.toMap(LatestOffer::userSubscriptionId, LatestOffer::offerType, (a, b) -> a));
        Set<Long> paid = ids.isEmpty() ? Set.of()
                : new HashSet<>(paymentTransactionRepository.findPaidSubscriptionIds(ids));
        List<Long> learnerIds = page.getContent().stream().map(row -> row.getUser().getId()).distinct().toList();
        Map<Long, LocalDate> lastActive = learnerIds.isEmpty() ? Map.of()
                : activityRepository.findLastActiveDays(learnerIds).stream()
                        .collect(Collectors.toMap(StudentDailyActivityRepository.LastActiveDay::studentId,
                                StudentDailyActivityRepository.LastActiveDay::day, (a, b) -> a));
        return PageResponse.of(page.map(subscription -> {
            ListInfo store = fromStore.get(subscription.getId());
            String source = sourceOf(store, paid.contains(subscription.getId()));
            StoreOrderOfferType offerType = offers.get(subscription.getId());
            return toResponse(subscription, now, source, store, offerType, lastActive.get(subscription.getUser().getId()));
        }));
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
        adminAuditService.record(AdminAuditAction.SUBSCRIPTION_GRANTED, saved.getId(), label(plan.getName()),
                days + " ngày cho học viên #" + learner.getId());
        return toResponse(saved, now, "ADMIN", null, null, null);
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
        adminAuditService.record(AdminAuditAction.SUBSCRIPTION_CANCELLED, id, label(subscription.getPlan().getName()),
                "Học viên #" + subscription.getUser().getId());
        return toResponse(subscription, now, paymentTransactionRepository.findPaidSubscriptionIds(List.of(id)).isEmpty()
                ? "ADMIN" : "VNPAY", null, null, null);
    }

    /** ACTIVE only while running; an ACTIVE row past its end date is EXPIRED (no job rewrites those). */
    static String state(UserSubscription subscription, LocalDateTime now) {
        if (subscription.getStatus() == SubscriptionStatus.ACTIVE) {
            return subscription.getEndDate() != null && subscription.getEndDate().isAfter(now) ? "ACTIVE" : "EXPIRED";
        }
        return subscription.getStatus().name();
    }

    private static String sourceOf(ListInfo store, boolean paidOnline) {
        if (store != null) {
            return store.store() == BillingStore.APPLE ? "APPLE" : "GOOGLE_PLAY";
        }
        return paidOnline ? "VNPAY" : "ADMIN";
    }

    private static AdminSubscriptionResponse toResponse(UserSubscription subscription, LocalDateTime now, String source,
                                                        ListInfo store, StoreOrderOfferType offerType,
                                                        LocalDate lastActiveOn) {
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
                .autoRenewing(store != null ? store.autoRenewing() : null)
                .storeState(store != null ? store.state().name() : null)
                .offerType(offerType != null ? offerType.name() : null)
                .sandbox(store != null && store.environment() == StoreEnvironment.SANDBOX)
                .lastActiveOn(lastActiveOn)
                .build();
    }

    private static String label(PlanName plan) {
        return plan == PlanName.PRO_MAX ? "Pro Max" : plan == PlanName.PREMIUM ? "Premium" : "Basic";
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(AppTimeZone.ZONE);
    }
}
