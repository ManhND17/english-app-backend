package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorMessageMode;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Tutor meters under /actuator/metrics/tutor.*: answer speed and outcome, refusals, search fallbacks. */
@Component
public class TutorMetrics {

    private static final Set<ErrorCode> REFUSALS = Set.of(ErrorCode.TUTOR_BUSY_ANSWERING, ErrorCode.TUTOR_OVERLOADED,
            ErrorCode.TUTOR_DAILY_LIMIT_REACHED, ErrorCode.TUTOR_RATE_LIMIT);

    private final MeterRegistry registry;
    private final TutorProperties properties;

    public TutorMetrics(MeterRegistry registry, TutorProperties properties) {
        this.registry = registry;
        this.properties = properties;
    }

    /** @param firstTextMillis {@code null} when the model wrote nothing */
    public void timing(long preparedMillis, Integer firstTextMillis) {
        timer("tutor.answer.prepare", "Question received to prompt ready: search and learner data")
                .record(Duration.ofMillis(preparedMillis));
        if (firstTextMillis != null) {
            timer("tutor.answer.first_text", "Question received to the first text shown")
                    .record(Duration.ofMillis(firstTextMillis));
        }
    }

    /** @param error the error of a FAILED answer; {@code null} otherwise */
    public void answered(TutorMessageMode mode, TutorMessageStatus status, ErrorCode error) {
        registry.counter("tutor.answers", "mode", mode.name(), "status", status.name(),
                "code", error == null ? "none" : String.valueOf(error.getCode()),
                "model", properties.answerModel()).increment();
    }

    /** Counts only the tutor's own limits; other errors are not refusals. */
    public void refused(ErrorCode code) {
        if (REFUSALS.contains(code)) {
            registry.counter("tutor.requests.refused", "code", String.valueOf(code.getCode())).increment();
        }
    }

    public void keywordOnlySearch() {
        registry.counter("tutor.retrieval.keyword_only").increment();
    }

    private Timer timer(String name, String description) {
        return Timer.builder(name).description(description).tag("model", properties.answerModel())
                .publishPercentiles(0.5, 0.95).register(registry);
    }
}
