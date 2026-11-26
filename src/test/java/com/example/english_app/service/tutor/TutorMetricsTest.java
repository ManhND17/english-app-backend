package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorMessageMode;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TutorMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final TutorMetrics metrics = new TutorMetrics(registry, new TutorProperties());

    @Test
    void onlyTheTutorsOwnLimitsCountAsRefusals() {
        metrics.refused(ErrorCode.TUTOR_RATE_LIMIT);
        metrics.refused(ErrorCode.TUTOR_DOCUMENT_NOT_FOUND);

        assertThat(registry.find("tutor.requests.refused").counters()).hasSize(1);
        assertThat(registry.get("tutor.requests.refused").tag("code", "9514").counter().count()).isEqualTo(1);
    }

    @Test
    void answersAreCountedByOutcomeAndTimed() {
        metrics.answered(TutorMessageMode.ASK, TutorMessageStatus.FAILED, ErrorCode.TUTOR_AI_UNAVAILABLE);
        metrics.timing(800, 2100);

        assertThat(registry.get("tutor.answers").tag("status", "FAILED").tag("code", "9504").counter().count())
                .isEqualTo(1);
        assertThat(registry.get("tutor.answer.first_text").timer().count()).isEqualTo(1);
        assertThat(registry.get("tutor.answer.prepare").timer().count()).isEqualTo(1);
    }
}
