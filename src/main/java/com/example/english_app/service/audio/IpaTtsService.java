package com.example.english_app.service.audio;

import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.example.english_app.dto.response.limit.RetryDetails;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class IpaTtsService {

    static final int MAX_LOCAL_CACHE_ENTRIES = 500;
    static final long MAX_LOCAL_CACHE_BYTES = 16L * 1024 * 1024;

    private final AzureTtsService azureTtsService;
    private final StringRedisTemplate redisTemplate;
    private final int rateLimitPerMinute;
    private final LinkedHashMap<String, byte[]> localCache = new LinkedHashMap<>(128, 0.75f, true);
    private long localCacheBytes = 0L;
    private final Map<String, AtomicInteger> inMemoryRateLimits = new ConcurrentHashMap<>();
    private final AtomicLong activeRateLimitSlot = new AtomicLong(-1L);

    @Autowired
    public IpaTtsService(
            AzureTtsService azureTtsService,
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Value("${tts.rate-limit-per-minute:60}") int rateLimitPerMinute) {
        this.azureTtsService = azureTtsService;
        this.redisTemplate = redisTemplate;
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    public byte[] streamTts(Long userId, String text, String type, String voice) {
        enforceRateLimit(userId);

        if (text == null || text.trim().isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "text không được để trống");
        }
        if (text.length() > 150) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "text không được vượt quá 150 ký tự");
        }

        String normalizedType = type != null ? type.trim().toUpperCase(Locale.ROOT) : "WORD";
        if (!"WORD".equals(normalizedType) && !"PHONEME".equals(normalizedType)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "type phải là 'WORD' hoặc 'PHONEME'");
        }

        String normalizedVoice = voice != null ? voice.trim().toUpperCase(Locale.ROOT) : "MALE";
        if (!"MALE".equals(normalizedVoice) && !"FEMALE".equals(normalizedVoice)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "voice phải là 'MALE' hoặc 'FEMALE'");
        }

        String trimmedText = text.trim();
        String normalizedText = "WORD".equals(normalizedType)
                ? trimmedText.toLowerCase(Locale.ROOT)
                : trimmedText;

        String cacheKey = normalizedType + ":" + normalizedVoice + ":" + normalizedText;

        byte[] cached = getFromLocalCache(cacheKey);
        if (cached != null) {
            return cached;
        }

        if (redisTemplate != null) {
            try {
                String base64 = redisTemplate.opsForValue().get("tts:cache:" + cacheKey);
                if (base64 != null) {
                    byte[] bytes = Base64.getDecoder().decode(base64);
                    cacheLocally(cacheKey, bytes);
                    return bytes;
                }
            } catch (Exception e) {
                log.warn("Failed to read TTS cache from Redis: {}", e.getMessage());
            }
        }

        String voiceName = "FEMALE".equals(normalizedVoice)
                ? AzureTtsService.VOICE_FEMALE_US
                : AzureTtsService.VOICE_MALE_US;

        byte[] audioBytes = "PHONEME".equals(normalizedType)
                ? azureTtsService.synthesizePhoneme(trimmedText, voiceName)
                : azureTtsService.synthesizeWord(normalizedText, voiceName);

        if (audioBytes != null && audioBytes.length > 0) {
            cacheLocally(cacheKey, audioBytes);
            if (redisTemplate != null) {
                try {
                    redisTemplate.opsForValue().set(
                            "tts:cache:" + cacheKey,
                            Base64.getEncoder().encodeToString(audioBytes),
                            7,
                            TimeUnit.DAYS
                    );
                } catch (Exception e) {
                    log.warn("Failed to write TTS cache to Redis: {}", e.getMessage());
                }
            }
        }

        return audioBytes;
    }

    private void enforceRateLimit(Long userId) {
        if (userId == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }

        long minuteSlot = System.currentTimeMillis() / 60_000L;
        String key = "tts_rate:user:" + userId + ":m:" + minuteSlot;

        if (redisTemplate != null) {
            try {
                Long count = redisTemplate.opsForValue().increment(key);
                if (count != null) {
                    if (count == 1L) {
                        redisTemplate.expire(key, 2, TimeUnit.MINUTES);
                    } else if (count == 2L) {
                        Long ttl = redisTemplate.getExpire(key);
                        if (ttl != null && ttl == -1L) {
                            redisTemplate.expire(key, 2, TimeUnit.MINUTES);
                        }
                    }
                    if (count > rateLimitPerMinute) {
                        throw new AppException(ErrorCode.RATE_LIMIT_EXCEEDED, RetryDetails.untilNextMinute());
                    }
                }
                return;
            } catch (AppException e) {
                throw e;
            } catch (Exception e) {
                log.warn("Failed to check TTS rate limit in Redis for user {}: {}", userId, e.getMessage());
            }
        }

        long previousSlot = activeRateLimitSlot.get();
        if (previousSlot != minuteSlot && activeRateLimitSlot.compareAndSet(previousSlot, minuteSlot)) {
            String suffix = ":m:" + minuteSlot;
            inMemoryRateLimits.keySet().removeIf(existingKey -> !existingKey.endsWith(suffix));
        }

        AtomicInteger counter = inMemoryRateLimits.computeIfAbsent(key, k -> new AtomicInteger(0));
        if (counter.incrementAndGet() > rateLimitPerMinute) {
            throw new AppException(ErrorCode.RATE_LIMIT_EXCEEDED, RetryDetails.untilNextMinute());
        }
    }

    private synchronized byte[] getFromLocalCache(String cacheKey) {
        return localCache.get(cacheKey);
    }

    private synchronized void cacheLocally(String cacheKey, byte[] bytes) {
        if (bytes.length > MAX_LOCAL_CACHE_BYTES) {
            return;
        }
        byte[] previous = localCache.put(cacheKey, bytes);
        if (previous != null) {
            localCacheBytes -= previous.length;
        }
        localCacheBytes += bytes.length;

        Iterator<Map.Entry<String, byte[]>> iterator = localCache.entrySet().iterator();
        while (iterator.hasNext()
                && (localCache.size() > MAX_LOCAL_CACHE_ENTRIES || localCacheBytes > MAX_LOCAL_CACHE_BYTES)) {
            Map.Entry<String, byte[]> eldest = iterator.next();
            localCacheBytes -= eldest.getValue().length;
            iterator.remove();
        }
    }

    synchronized void clearLocalCache() {
        localCache.clear();
        localCacheBytes = 0L;
        inMemoryRateLimits.clear();
        activeRateLimitSlot.set(-1L);
    }
}
