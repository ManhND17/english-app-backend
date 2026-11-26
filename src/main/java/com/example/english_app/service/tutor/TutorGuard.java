package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.dto.response.limit.RetryDetails;
import com.example.english_app.dto.response.tutor.TutorConfigResponse;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.tutor.port.TutorPlanPort;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Limits of the tutor: one answer at a time per user, a bounded number per instance, questions per minute, and
 * questions per day from the student's plan (subscription_plans.tutor_daily_limit) capped by tutor.daily-limit.
 */
@Component
public class TutorGuard {

    private static final Duration USER_LOCK_TTL = Duration.ofSeconds(130);
    private static final Duration CANCEL_TTL = Duration.ofMinutes(5);
    private static final long PERMIT_WAIT_MILLIS = 2000;
    /** Suggested wait after 9502/9503; an answer usually finishes within this time. */
    static final RetryDetails RETRY_BUSY = new RetryDetails(5);
    private static final DefaultRedisScript<Long> RELEASE_IF_OWNER = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);
    // A refund after midnight would otherwise push the new day's counter below zero.
    private static final DefaultRedisScript<Long> DECREMENT_IF_POSITIVE = new DefaultRedisScript<>(
            "if tonumber(redis.call('get', KEYS[1]) or '0') > 0 then return redis.call('decr', KEYS[1]) "
                    + "else return 0 end",
            Long.class);

    private final StringRedisTemplate redis;
    private final TutorProperties properties;
    private final TutorPlanPort plans;
    private final Semaphore answers;

    public TutorGuard(StringRedisTemplate redis, TutorProperties properties, TutorPlanPort plans) {
        this.redis = redis;
        this.properties = properties;
        this.plans = plans;
        this.answers = new Semaphore(properties.getMaxConcurrentAnswers());
    }

    /**
     * @param dailyLimit questions per day; {@code null} = unlimited
     * @param plan the student's plan; {@code null} for teachers and administrators
     * @param upgradeTo a plan with more questions, offered when the plan's own limit is the one reached
     */
    public record Quota(Integer dailyLimit, PlanName plan, PlanName upgradeTo) {
    }

    /** Held while one answer is written; released through {@link #release}. */
    public record Slot(long userId, String token) {
    }

    public void requireEnabled() {
        if (!properties.isEnabled()) {
            throw ErrorCode.TUTOR_DISABLED.toException();
        }
    }

    public void checkLength(String content) {
        if (content != null && content.length() > properties.getMaxMessageChars()) {
            throw ErrorCode.TUTOR_MESSAGE_TOO_LONG.toException();
        }
    }

    /**
     * One answer at a time per user (on every instance, through Redis) and a bounded number per instance.
     *
     * @throws com.example.english_app.exception.AppException TUTOR_BUSY_ANSWERING or TUTOR_OVERLOADED
     */
    public Slot acquire(long userId) {
        String token = UUID.randomUUID().toString();
        Boolean locked = redis.opsForValue().setIfAbsent(userLockKey(userId), token, USER_LOCK_TTL);
        if (!Boolean.TRUE.equals(locked)) {
            throw new AppException(ErrorCode.TUTOR_BUSY_ANSWERING, RETRY_BUSY);
        }
        boolean permitted;
        try {
            permitted = answers.tryAcquire(PERMIT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            permitted = false;
        }
        if (!permitted) {
            releaseUserLock(userId, token);
            throw new AppException(ErrorCode.TUTOR_OVERLOADED, RETRY_BUSY);
        }
        return new Slot(userId, token);
    }

    /** Answers being written on this instance now. */
    public int activeAnswers() {
        return properties.getMaxConcurrentAnswers() - answers.availablePermits();
    }

    public void release(Slot slot) {
        answers.release();
        releaseUserLock(slot.userId(), slot.token());
    }

    public Quota quota(TutorUser user) {
        Integer cap = properties.getDailyLimit();
        if (!user.student()) {
            return new Quota(cap, null, null);
        }
        TutorPlanPort.StudentQuota student = plans.studentQuota(user.id());
        if (student.dailyLimit() == null || (cap != null && cap <= student.dailyLimit())) {
            return new Quota(cap, student.plan(), null);
        }
        return new Quota(student.dailyLimit(), student.plan(), student.upgradeTo());
    }

    /** @throws AppException TUTOR_RATE_LIMIT past tutor.per-minute-limit questions in this clock minute */
    public void checkRate(long userId) {
        int limit = properties.getPerMinuteLimit();
        if (limit <= 0) {
            return;
        }
        String key = "tutor:minute:" + userId + ":" + System.currentTimeMillis() / 60_000;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1) {
            redis.expire(key, Duration.ofMinutes(2));
        }
        if (count != null && count > limit) {
            throw new AppException(ErrorCode.TUTOR_RATE_LIMIT, RetryDetails.untilNextMinute());
        }
    }

    /**
     * Counts every question, so usage can be shown even without a limit; a refused one is not counted.
     *
     * @throws AppException TUTOR_DAILY_LIMIT_REACHED
     */
    public void countQuestion(long userId, Quota quota) {
        String key = dailyKey(userId);
        Long used = redis.opsForValue().increment(key);
        redis.expire(key, Duration.ofDays(2));
        Integer limit = quota.dailyLimit();
        if (limit != null && used != null && used > limit) {
            redis.opsForValue().decrement(key);
            throw new AppException(ErrorCode.TUTOR_DAILY_LIMIT_REACHED,
                    LimitDetails.daily(LimitType.TUTOR_DAILY, quota.plan(), limit, quota.upgradeTo()));
        }
    }

    /** Gives a question back when the server, not the user, made it fail. */
    public void refundQuestion(long userId) {
        redis.execute(DECREMENT_IF_POSITIVE, List.of(dailyKey(userId)));
    }

    /** The limits the app applies before sending; answered even while the tutor is turned off. */
    public TutorConfigResponse config(TutorUser user) {
        TutorProperties.Attachment attachment = properties.getAttachment();
        return new TutorConfigResponse(properties.isEnabled(), properties.getMaxMessageChars(),
                quota(user).dailyLimit(), new TutorConfigResponse.Attachment(TutorDocumentService.ATTACHMENT_TYPES,
                        attachment.getMaxBytes(), attachment.getMaxPerConversation(), attachment.getTtl().toDays()));
    }

    public boolean enabled() {
        return properties.isEnabled();
    }

    public int questionsToday(long userId) {
        String used = redis.opsForValue().get(dailyKey(userId));
        return used == null ? 0 : Math.max(0, Integer.parseInt(used));
    }

    public void requestCancel(long messageId) {
        redis.opsForValue().set(cancelKey(messageId), "1", CANCEL_TTL);
    }

    public boolean cancelRequested(long messageId) {
        return Boolean.TRUE.equals(redis.hasKey(cancelKey(messageId)));
    }

    private void releaseUserLock(long userId, String token) {
        redis.execute(RELEASE_IF_OWNER, List.of(userLockKey(userId)), token);
    }

    private static String dailyKey(long userId) {
        return "tutor:daily:" + userId + ":" + AppTimeZone.now().toLocalDate();
    }

    private static String userLockKey(long userId) {
        return "tutor:busy:" + userId;
    }

    private static String cancelKey(long messageId) {
        return "tutor:cancel:" + messageId;
    }
}
