package com.example.english_app.service.adaptive.event;

import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearningEventStatus;
import com.example.english_app.repository.adaptive.LearningEventQueueStore;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LearningEventProcessor {

    private final LearningEventRepository eventRepository;
    private final LearningEventRouter router;
    private final LearningEventQueueStore queueStore;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(UUID eventId, String correlationId, LocalDateTime processedAt) {
        LearningEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Claimed learning event does not exist"));
        if (event.getStatus() != LearningEventStatus.PROCESSING
                || !Objects.equals(event.getCorrelationId(), correlationId)) {
            return;
        }

        router.route(event);
        // Conditional SQL instead of mutating the entity: consumers may run bulk updates that detach it,
        // and the claim may have been released and re-claimed while consumers ran.
        if (queueStore.markDone(eventId, correlationId, processedAt) != 1) {
            throw new IllegalStateException("Learning event claim was lost before completion");
        }
    }
}
