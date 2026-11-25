package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.exception.ErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Technical limits of the tutor (spec §6); there is no question quota unless tutor.daily-limit is set. */
@Component
public class TutorGuard {

    private static final Duration USER_LOCK_TTL = Duration.ofSeconds(130);
    private static final Duration CANCEL_TTL = Duration.ofMinutes(5);
    private static final long PERMIT_WAIT_MILLIS = 2000;
    private static final DefaultRedisScript<Long> RELEASE_IF_OWNER = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redis;
    private final TutorProperties properties;
    private final Semaphore answers;

    public TutorGuard(StringRedisTemplate redis, TutorProperties properties) {
        this.redis = redis;
        this.properties = properties;
        this.answers = new Semaphore(properties.getMaxConcurrentAnswers());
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
            throw ErrorCode.TUTOR_BUSY_ANSWERING.toException();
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
            throw ErrorCode.TUTOR_OVERLOADED.toException();
        }
        return new Slot(userId, token);
    }

    public void release(Slot slot) {
        answers.release();
        releaseUserLock(slot.userId(), slot.token());
    }

    /** Counts a question against tutor.daily-limit when one is configured (spec D3: none by default). */
    public void countQuestion(long userId) {
        Integer limit = properties.getDailyLimit();
        if (limit == null) {
            return;
        }
        String key = "tutor:daily:" + userId + ":" + AppTimeZone.now().toLocalDate();
        Long used = redis.opsForValue().increment(key);
        redis.expire(key, Duration.ofDays(2));
        if (used != null && used > limit) {
            redis.opsForValue().decrement(key);
            throw ErrorCode.TUTOR_DAILY_LIMIT_REACHED.toException();
        }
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

    private static String userLockKey(long userId) {
        return "tutor:busy:" + userId;
    }

    private static String cancelKey(long messageId) {
        return "tutor:cancel:" + messageId;
    }
}
