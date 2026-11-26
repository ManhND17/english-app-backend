package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.dto.response.limit.RetryDetails;
import com.example.english_app.dto.response.tutor.TutorConfigResponse;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.tutor.port.TutorPlanPort;
import com.example.english_app.service.tutor.port.TutorPlanPort.StudentQuota;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TutorGuardTest {

    private static final TutorUser STUDENT = new TutorUser(5, Role.STUDENT);
    private static final TutorUser TEACHER = new TutorUser(6, Role.TEACHER);

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final TutorPlanPort plans = mock(TutorPlanPort.class);
    private final TutorProperties properties = new TutorProperties();

    TutorGuardTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    private TutorGuard guard() {
        return new TutorGuard(redis, properties, plans);
    }

    @Test
    void configIsAnsweredWhileTheTutorIsOff() {
        when(plans.studentQuota(5)).thenReturn(new StudentQuota(PlanName.BASIC, null, null));

        TutorConfigResponse config = guard().config(STUDENT);

        assertThat(config.enabled()).isFalse();
        assertThat(config.maxMessageChars()).isEqualTo(1000);
        assertThat(config.dailyLimit()).isNull();
        assertThat(config.attachment().fileTypes())
                .containsExactly(TutorFileType.PDF, TutorFileType.DOCX, TutorFileType.PPTX, TutorFileType.TXT);
        assertThat(config.attachment().maxPerConversation()).isEqualTo(3);
        assertThat(config.attachment().retentionDays()).isEqualTo(7);
    }

    @Test
    void aStudentGetsThePlanLimitAndTheUpgradeThatRaisesIt() {
        when(plans.studentQuota(5)).thenReturn(new StudentQuota(PlanName.BASIC, 20, PlanName.PREMIUM));

        assertThat(guard().quota(STUDENT)).isEqualTo(new TutorGuard.Quota(20, PlanName.BASIC, PlanName.PREMIUM));
    }

    @Test
    void aLowerServerCapWinsAndThenUpgradingWouldNotHelp() {
        properties.setDailyLimit(10);
        when(plans.studentQuota(5)).thenReturn(new StudentQuota(PlanName.BASIC, 20, PlanName.PREMIUM));

        assertThat(guard().quota(STUDENT)).isEqualTo(new TutorGuard.Quota(10, PlanName.BASIC, null));
    }

    @Test
    void teachersAreLimitedOnlyByTheServerCap() {
        assertThat(guard().quota(TEACHER)).isEqualTo(new TutorGuard.Quota(null, null, null));
        verify(plans, never()).studentQuota(6);
    }

    @Test
    void theDailyLimitErrorTellsTheLimitTheResetAndTheUpgrade() {
        when(values.increment(startsWith("tutor:daily:5:"))).thenReturn(21L);

        assertThatThrownBy(() -> guard().countQuestion(5, new TutorGuard.Quota(20, PlanName.BASIC, PlanName.PREMIUM)))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_DAILY_LIMIT_REACHED);
                    assertThat(e.getData()).isEqualTo(new LimitDetails(LimitType.TUTOR_DAILY, PlanName.BASIC, 20, 20,
                            LimitDetails.startOfTomorrow(), PlanName.PREMIUM));
                });
        verify(values).decrement(startsWith("tutor:daily:5:"));
    }

    @Test
    void questionsAreCountedEvenWithoutALimit() {
        when(values.increment(startsWith("tutor:daily:5:"))).thenReturn(40L);

        guard().countQuestion(5, new TutorGuard.Quota(null, PlanName.PREMIUM, null));

        verify(values, never()).decrement(anyString());
    }

    @Test
    void tooManyQuestionsInAMinuteAreRefusedWithARetryTime() {
        when(values.increment(startsWith("tutor:minute:5:"))).thenReturn(11L);

        assertThatThrownBy(() -> guard().checkRate(5))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_RATE_LIMIT);
                    assertThat(e.getData()).isInstanceOf(RetryDetails.class);
                });
    }

    @Test
    void thePerMinuteLimitCanBeTurnedOff() {
        properties.setPerMinuteLimit(0);

        guard().checkRate(5);

        verify(values, never()).increment(anyString());
    }

    @Test
    void aBusyUserIsToldWhenToRetry() {
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        assertThatThrownBy(() -> guard().acquire(5))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_BUSY_ANSWERING);
                    assertThat(e.getData()).isEqualTo(new RetryDetails(5));
                });
    }

    @Test
    void questionsTodayNeverGoesBelowZero() {
        when(values.get("tutor:daily:5:" + AppTimeZone.now().toLocalDate())).thenReturn("-1");

        assertThat(guard().questionsToday(5)).isZero();
    }
}
