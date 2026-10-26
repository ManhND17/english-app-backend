package com.example.english_app.service.audio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;

@ExtendWith(MockitoExtension.class)
class IpaTtsServiceTest {

    @Mock private AzureTtsService azureTtsService;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    private IpaTtsService ipaTtsService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ipaTtsService = new IpaTtsService(azureTtsService, redisTemplate, 60);
    }

    @Test
    void springApplicationContextInstantiatesIpaTtsServiceWithAndWithoutRedisBean() {
        try (AnnotationConfigApplicationContext ctxWithoutRedis = new AnnotationConfigApplicationContext()) {
            ctxWithoutRedis.registerBean(AzureTtsService.class, () -> mock(AzureTtsService.class));
            ctxWithoutRedis.register(IpaTtsService.class);
            ctxWithoutRedis.refresh();
            assertThat(ctxWithoutRedis.getBean(IpaTtsService.class)).isNotNull();
        }

        try (AnnotationConfigApplicationContext ctxWithRedis = new AnnotationConfigApplicationContext()) {
            ctxWithRedis.registerBean(AzureTtsService.class, () -> mock(AzureTtsService.class));
            ctxWithRedis.registerBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class));
            ctxWithRedis.register(IpaTtsService.class);
            ctxWithRedis.refresh();
            assertThat(ctxWithRedis.getBean(IpaTtsService.class)).isNotNull();
        }
    }

    @Test
    void streamTts_synthesizesAndReturnsAudio() {
        byte[] expected = new byte[] { 1, 2, 3 };
        when(valueOperations.increment(anyString())).thenReturn(1L);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(azureTtsService.synthesizeWord("cat", AzureTtsService.VOICE_MALE_US)).thenReturn(expected);

        byte[] result = ipaTtsService.streamTts(1L, "cat", "WORD", "MALE");

        assertThat(result).isEqualTo(expected);
        verify(azureTtsService).synthesizeWord("cat", AzureTtsService.VOICE_MALE_US);
        verify(valueOperations).set(eq("tts:cache:WORD:MALE:cat"), anyString(), eq(7L), eq(TimeUnit.DAYS));
    }

    @Test
    void streamTts_secondCallWithSameInputReturnsCachedAudioWithoutCallingAzure() {
        byte[] expected = new byte[] { 1, 2, 3 };
        when(valueOperations.increment(anyString())).thenReturn(1L, 2L);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(azureTtsService.synthesizeWord("dog", AzureTtsService.VOICE_FEMALE_US)).thenReturn(expected);

        byte[] firstResult = ipaTtsService.streamTts(1L, "dog", "WORD", "FEMALE");
        byte[] secondResult = ipaTtsService.streamTts(1L, "dog", "WORD", "FEMALE");

        assertThat(firstResult).isEqualTo(expected);
        assertThat(secondResult).isEqualTo(expected);
        verify(azureTtsService, times(1)).synthesizeWord("dog", AzureTtsService.VOICE_FEMALE_US);
    }

    @Test
    void localCacheEvictsLeastRecentlyUsedEntriesWhileKeepingHotEntryWhenByteBudgetExceeded() {
        IpaTtsService serviceWithoutRedis = new IpaTtsService(azureTtsService, null, 100);
        byte[] sixMb = new byte[6 * 1024 * 1024];
        when(azureTtsService.synthesizeWord(anyString(), anyString())).thenReturn(sixMb);

        serviceWithoutRedis.streamTts(1L, "hot", "WORD", "MALE");
        serviceWithoutRedis.streamTts(1L, "cold", "WORD", "MALE");
        serviceWithoutRedis.streamTts(1L, "hot", "WORD", "MALE");
        serviceWithoutRedis.streamTts(1L, "newest", "WORD", "MALE");

        serviceWithoutRedis.streamTts(1L, "hot", "WORD", "MALE");
        serviceWithoutRedis.streamTts(1L, "cold", "WORD", "MALE");

        verify(azureTtsService, times(1)).synthesizeWord("hot", AzureTtsService.VOICE_MALE_US);
        verify(azureTtsService, times(2)).synthesizeWord("cold", AzureTtsService.VOICE_MALE_US);
    }

    @Test
    void streamTts_normalizesWordCaseForCacheHit() {
        byte[] expected = new byte[] { 4, 5, 6 };
        when(valueOperations.increment(anyString())).thenReturn(1L, 2L);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(azureTtsService.synthesizeWord("apple", AzureTtsService.VOICE_MALE_US)).thenReturn(expected);

        byte[] firstResult = ipaTtsService.streamTts(1L, "Apple", "WORD", "MALE");
        byte[] secondResult = ipaTtsService.streamTts(1L, "apple", "WORD", "MALE");

        assertThat(firstResult).isEqualTo(expected);
        assertThat(secondResult).isEqualTo(expected);
        verify(azureTtsService, times(1)).synthesizeWord("apple", AzureTtsService.VOICE_MALE_US);
    }

    @Test
    void streamTts_synthesizesPhonemeCorrectly() {
        byte[] expected = new byte[] { 7, 8, 9 };
        when(valueOperations.increment(anyString())).thenReturn(1L);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(azureTtsService.synthesizePhoneme("ʃ", AzureTtsService.VOICE_MALE_US)).thenReturn(expected);

        byte[] result = ipaTtsService.streamTts(1L, "ʃ", "PHONEME", "MALE");

        assertThat(result).isEqualTo(expected);
        verify(azureTtsService).synthesizePhoneme("ʃ", AzureTtsService.VOICE_MALE_US);
    }

    @Test
    void streamTts_returnsRedisCachedAudioDirectly() {
        byte[] expected = new byte[] { 9, 8, 7 };
        String base64 = Base64.getEncoder().encodeToString(expected);
        when(valueOperations.increment(anyString())).thenReturn(1L);
        when(valueOperations.get("tts:cache:WORD:MALE:hello")).thenReturn(base64);

        byte[] result = ipaTtsService.streamTts(1L, "hello", "WORD", "MALE");

        assertThat(result).isEqualTo(expected);
        verify(azureTtsService, never()).synthesizeWord(any(), any());
    }

    @Test
    void streamTts_rejectsNullOrBlankText() {
        when(valueOperations.increment(anyString())).thenReturn(1L);

        assertThatThrownBy(() -> ipaTtsService.streamTts(1L, "", "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);

        assertThatThrownBy(() -> ipaTtsService.streamTts(1L, "   ", "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);

        assertThatThrownBy(() -> ipaTtsService.streamTts(1L, null, "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void streamTts_rejectsOversizedText() {
        when(valueOperations.increment(anyString())).thenReturn(1L);
        String oversized = "a".repeat(151);

        assertThatThrownBy(() -> ipaTtsService.streamTts(1L, oversized, "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void streamTts_rejectsInvalidTypeAndVoice() {
        when(valueOperations.increment(anyString())).thenReturn(1L);

        assertThatThrownBy(() -> ipaTtsService.streamTts(1L, "test", "INVALID", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);

        assertThatThrownBy(() -> ipaTtsService.streamTts(1L, "test", "WORD", "ROBOT"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    void streamTts_rejectsNullUserId() {
        assertThatThrownBy(() -> ipaTtsService.streamTts(null, "cat", "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void streamTts_enforcesRateLimitWhenExceeded() {
        IpaTtsService limitedService = new IpaTtsService(azureTtsService, redisTemplate, 2);
        when(valueOperations.increment(anyString())).thenReturn(1L, 2L, 3L);

        limitedService.streamTts(1L, "one", "WORD", "MALE");
        limitedService.streamTts(1L, "two", "WORD", "MALE");

        assertThatThrownBy(() -> limitedService.streamTts(1L, "three", "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.RATE_LIMIT_EXCEEDED);
    }

    @Test
    void streamTts_recoversMissingRedisRateLimitTtlOnSecondIncrement() {
        when(valueOperations.increment(anyString())).thenReturn(2L);
        when(redisTemplate.getExpire(anyString())).thenReturn(-1L);
        when(azureTtsService.synthesizeWord("cat", AzureTtsService.VOICE_MALE_US)).thenReturn(new byte[] { 1 });

        ipaTtsService.streamTts(1L, "cat", "WORD", "MALE");

        verify(redisTemplate).expire(anyString(), eq(2L), eq(TimeUnit.MINUTES));
    }

    @Test
    void streamTts_inMemoryRateLimitWorksWhenRedisTemplateNull() {
        IpaTtsService inMemoryService = new IpaTtsService(azureTtsService, null, 2);
        when(azureTtsService.synthesizeWord(anyString(), anyString())).thenReturn(new byte[] { 1 });

        inMemoryService.streamTts(99L, "a", "WORD", "MALE");
        inMemoryService.streamTts(99L, "b", "WORD", "MALE");

        assertThatThrownBy(() -> inMemoryService.streamTts(99L, "c", "WORD", "MALE"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.RATE_LIMIT_EXCEEDED);
    }

    @Test
    void streamTts_gracefullyHandlesRedisExceptions() {
        when(valueOperations.increment(anyString())).thenThrow(new RuntimeException("Redis connection refused"));
        when(valueOperations.get(anyString())).thenThrow(new RuntimeException("Redis timeout"));
        when(azureTtsService.synthesizeWord("cat", AzureTtsService.VOICE_MALE_US)).thenReturn(new byte[] { 1 });

        byte[] result = ipaTtsService.streamTts(1L, "cat", "WORD", "MALE");

        assertThat(result).isEqualTo(new byte[] { 1 });
        verify(azureTtsService).synthesizeWord("cat", AzureTtsService.VOICE_MALE_US);
    }
}
