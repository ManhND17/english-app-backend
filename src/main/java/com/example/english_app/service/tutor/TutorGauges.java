package com.example.english_app.service.tutor;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Load of this instance, read when the metrics are scraped. */
@Component
@RequiredArgsConstructor
public class TutorGauges implements MeterBinder {

    private final TutorGuard guard;
    private final DocumentProcessor documents;

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("tutor.answers.active", guard, TutorGuard::activeAnswers)
                .description("Answers being written on this instance").register(registry);
        Gauge.builder("tutor.attachments.pending_bytes", documents, DocumentProcessor::pendingBytes)
                .description("Uploaded attachment bytes waiting in memory to be read").baseUnit("bytes")
                .register(registry);
    }
}
