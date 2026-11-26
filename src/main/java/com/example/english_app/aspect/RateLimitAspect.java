package com.example.english_app.aspect;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.example.english_app.annotation.RateLimitedAi;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.AiLimitHitStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.AiRateLimiterService;
import com.example.english_app.service.speaking.SpeakingQuotaIdentity;
import com.example.english_app.service.subscription.AiPlanLimits;
import com.example.english_app.util.EmailUtils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class RateLimitAspect {
    private final AiRateLimiterService rateLimiterService;
    private final UserRepository userRepository;
    private final AiPlanLimits planLimits;
    private final HttpServletRequest request;
    private final SpeakingQuotaIdentity speakingQuota;
    private final AiLimitHitStore limitHitStore;

    @Around("@annotation(rateLimitedAi)")
    public Object checkRateLimit(ProceedingJoinPoint joinPoint, RateLimitedAi rateLimitedAi) throws Throwable {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.INVALID_TOKEN);
        }

        String email = EmailUtils.normalize(authentication.getName());
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (rateLimitedAi.idempotent()) {
            String key = request.getHeader("Idempotency-Key");
            if (key == null || !key.matches("[A-Za-z0-9_-]{8,100}")) {
                throw ErrorCode.INVALID_REQUEST.toException();
            }
            if (speakingQuota.committed(user.getId(), request.getRequestURI(), key)) {
                return joinPoint.proceed();
            }
        }

        AiPlanLimits.Limits limits = planLimits.of(user);
        Integer limit = limits.dailyAiLimit();
        if (limit == null) {
            log.info("User {} is on a paid plan, bypassing AI rate limit", email);
            return joinPoint.proceed();
        }

        boolean isAllowed = rateLimiterService.checkAndIncrementUsage(email, limit);

        if (!isAllowed) {
            log.warn("User {} exceeded AI quota limit of {}", email, limit);
            recordLimitHit(user.getId());
            throw new AppException(ErrorCode.QUOTA_EXCEEDED, LimitDetails.daily(LimitType.AI_DAILY, limits.plan(),
                    limit, planLimits.upgradeFor(limits.plan(), AiPlanLimits.Limits::dailyAiLimit)));
        }
        try {
            return joinPoint.proceed();
        } catch (Throwable e) {
            if (serverFault(e)) {
                rateLimiterService.refund(email);
            }
            throw e;
        }
    }

    /** The learner keeps the turn when the server or the AI failed, not when the request itself was wrong. */
    static boolean serverFault(Throwable e) {
        return !(e instanceof AppException app) || app.getErrorCode().getHttpStatus().is5xxServerError();
    }

    /** Only feeds the admin's statistics, so a failure here must not change the learner's answer. */
    private void recordLimitHit(Long userId) {
        try {
            limitHitStore.record(userId, AppTimeZone.now().toLocalDate());
        } catch (RuntimeException e) {
            log.warn("Could not record AI limit hit: userId={}", userId, e);
        }
    }
}
