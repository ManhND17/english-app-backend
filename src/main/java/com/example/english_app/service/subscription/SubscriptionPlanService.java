package com.example.english_app.service.subscription;

import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.audit.AdminAudited;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.dto.request.SubscriptionPlanRequest;
import com.example.english_app.dto.response.SubscriptionPlanResponse;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SubscriptionPlanService {

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final UserSubscriptionRepository userSubscriptionRepository;
    private final CourseRepository courseRepository;

    @Transactional(readOnly = true)
    public Page<SubscriptionPlanResponse> getAllPlans(PlanName name, Pageable pageable) {
        return subscriptionPlanRepository.findByName(name, pageable)
                .map(SubscriptionPlanService::toResponse);
    }

    @Transactional(readOnly = true)
    public SubscriptionPlanResponse getPlanById(Long id) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PLAN_NOT_FOUND));
        return toResponse(plan);
    }

    private static SubscriptionPlanResponse toResponse(SubscriptionPlan plan) {
        return SubscriptionPlanResponse.fromEntity(plan, PlanDescriptionTemplate.render(plan));
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.PLAN_CREATED, targetId = "#result.id", targetLabel = "#result.name.name()", detail = "'Giá ' + #result.price + ' · ' + #result.durationDays + ' ngày'")
    public SubscriptionPlanResponse createPlan(SubscriptionPlanRequest request) {
        PlanDescriptionTemplate.validate(request.getDescription());
        if (subscriptionPlanRepository.findByName(request.getName()).isPresent()) {
            throw new AppException(ErrorCode.PLAN_ALREADY_EXISTS);
        }

        SubscriptionPlan plan = SubscriptionPlan.builder()
                .name(request.getName())
                .price(request.getPrice())
                .durationDays(request.getDurationDays())
                .aiPromptLimit(request.getAiPromptLimit())
                .customScenarioLimit(request.getCustomScenarioLimit())
                .customSessionTurnLimit(request.getCustomSessionTurnLimit())
                .tutorDailyLimit(tutorDailyLimit(request.getTutorDailyLimit()))
                .description(request.getDescription())
                .build();

        return toResponse(subscriptionPlanRepository.save(plan));
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.PLAN_UPDATED, targetId = "#id", targetLabel = "#result.name.name()", detail = "'Giá ' + #result.price + ' · ' + #result.durationDays + ' ngày'")
    public SubscriptionPlanResponse updatePlan(Long id, SubscriptionPlanRequest request) {
        PlanDescriptionTemplate.validate(request.getDescription());
        SubscriptionPlan plan = subscriptionPlanRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PLAN_NOT_FOUND));

        // The tier is the plan's identity: courses, entitlements and AI limits all refer to it by name.
        if (request.getName() != null && request.getName() != plan.getName()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không đổi được loại gói; hãy sửa giá, thời hạn hoặc giới hạn");
        }

        plan.setPrice(request.getPrice());
        plan.setDurationDays(request.getDurationDays());
        plan.setAiPromptLimit(request.getAiPromptLimit());
        // Admin clients that do not know these fields yet must not reset them.
        if (request.getCustomScenarioLimit() != null) {
            plan.setCustomScenarioLimit(request.getCustomScenarioLimit());
        }
        if (request.getCustomSessionTurnLimit() != null) {
            plan.setCustomSessionTurnLimit(request.getCustomSessionTurnLimit());
        }
        if (request.getTutorDailyLimit() != null) {
            plan.setTutorDailyLimit(tutorDailyLimit(request.getTutorDailyLimit()));
        }
        plan.setDescription(request.getDescription());
        if (request.getGoogleProductId() != null) {
            String productId = request.getGoogleProductId().trim();
            if (!productId.isEmpty() && !productId.equals(plan.getGoogleProductId())
                    && subscriptionPlanRepository.findByGoogleProductId(productId).isPresent()) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Google Play product id đã gắn với gói khác");
            }
            plan.setGoogleProductId(productId.isEmpty() ? null : productId);
        }
        if (request.getAppleProductId() != null) {
            String productId = request.getAppleProductId().trim();
            if (!productId.isEmpty() && !productId.equals(plan.getAppleProductId())
                    && subscriptionPlanRepository.findByAppleProductId(productId).isPresent()) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "App Store product id đã gắn với gói khác");
            }
            plan.setAppleProductId(productId.isEmpty() ? null : productId);
        }

        return toResponse(subscriptionPlanRepository.save(plan));
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.PLAN_DELETED, targetId = "#id")
    public void deletePlan(Long id) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PLAN_NOT_FOUND));
        // BASIC is every learner's default; a tier still required by a course or held by a subscription stays.
        if (plan.getName() == PlanName.BASIC || courseRepository.existsByRequiredPlan(plan.getName())
                || userSubscriptionRepository.existsByPlanId(plan.getId())) {
            throw new AppException(ErrorCode.PLAN_IN_USE);
        }
        subscriptionPlanRepository.delete(plan);
    }

    /** -1 in a request means unlimited, stored as null. */
    private static Integer tutorDailyLimit(Integer requested) {
        return requested == null || requested < 0 ? null : requested;
    }
}
