package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.dto.response.limit.RetryDetails;
import com.example.english_app.dto.response.tutor.TutorConfigResponse;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TutorGuardTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final TutorProperties properties = new TutorProperties();

    TutorGuardTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void configIsAnsweredWhileTheTutorIsOff() {
        TutorConfigResponse config = new TutorGuard(redis, properties).config();

        assertThat(config.enabled()).isFalse();
        assertThat(config.maxMessageChars()).isEqualTo(1000);
        assertThat(config.dailyLimit()).isNull();
        assertThat(config.attachment().fileTypes())
                .containsExactly(TutorFileType.PDF, TutorFileType.DOCX, TutorFileType.PPTX, TutorFileType.TXT);
        assertThat(config.attachment().maxPerConversation()).isEqualTo(3);
        assertThat(config.attachment().retentionDays()).isEqualTo(7);
    }

    @Test
    void theDailyLimitErrorTellsTheLimitAndTheReset() {
        properties.setDailyLimit(20);
        when(values.increment(anyString())).thenReturn(21L);
        TutorGuard guard = new TutorGuard(redis, properties);

        assertThatThrownBy(() -> guard.countQuestion(5))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_DAILY_LIMIT_REACHED);
                    assertThat(e.getData()).isEqualTo(new LimitDetails(LimitType.TUTOR_DAILY, null, 20, 20,
                            LimitDetails.startOfTomorrow(), null));
                });
    }

    @Test
    void aBusyUserIsToldWhenToRetry() {
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        assertThatThrownBy(() -> new TutorGuard(redis, properties).acquire(5))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_BUSY_ANSWERING);
                    assertThat(e.getData()).isEqualTo(new RetryDetails(5));
                });
    }

    @Test
    void questionsTodayIsZeroWithoutALimitAndCappedWithOne() {
        assertThat(new TutorGuard(redis, properties).questionsToday(5)).isZero();

        properties.setDailyLimit(20);
        when(values.get("tutor:daily:5:" + AppTimeZone.now().toLocalDate())).thenReturn("23");
        assertThat(new TutorGuard(redis, properties).questionsToday(5)).isEqualTo(20);
    }
}
