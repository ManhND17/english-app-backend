package com.example.english_app.service.adaptive.event;

import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearningEventStatus;
import com.example.english_app.repository.adaptive.LearningEventQueueStore;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearningEventProcessorTest {

    @Mock private LearningEventRepository eventRepository;
    @Mock private LearningEventRouter router;
    @Mock private LearningEventQueueStore queueStore;

    @Test
    void marksClaimedEventDoneAfterConsumersSucceed() {
        UUID eventId = UUID.randomUUID();
        LocalDateTime processedAt = LocalDateTime.now();
        LearningEvent event = processingEvent("claim-1");
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(queueStore.markDone(eventId, "claim-1", processedAt)).thenReturn(1);

        processor().process(eventId, "claim-1", processedAt);

        verify(router).route(event);
        verify(queueStore).markDone(eventId, "claim-1", processedAt);
    }

    @Test
    void lostClaimFailsSoConsumerWritesRollBack() {
        UUID eventId = UUID.randomUUID();
        LocalDateTime processedAt = LocalDateTime.now();
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(processingEvent("claim-1")));
        when(queueStore.markDone(eventId, "claim-1", processedAt)).thenReturn(0);

        assertThatThrownBy(() -> processor().process(eventId, "claim-1", processedAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void doesNotMarkDoneWhenConsumerFails() {
        UUID eventId = UUID.randomUUID();
        LearningEvent event = processingEvent("claim-1");
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        doThrow(new IllegalStateException("consumer failed")).when(router).route(event);

        assertThatThrownBy(() -> processor().process(eventId, "claim-1", LocalDateTime.now()))
                .isInstanceOf(IllegalStateException.class);

        verify(queueStore, never()).markDone(any(), any(), any());
    }

    @Test
    void ignoresAStaleClaim() {
        UUID eventId = UUID.randomUUID();
        LearningEvent event = processingEvent("new-claim");
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));

        processor().process(eventId, "old-claim", LocalDateTime.now());

        verify(router, never()).route(event);
        verify(queueStore, never()).markDone(any(), any(), any());
    }

    private LearningEventProcessor processor() {
        return new LearningEventProcessor(eventRepository, router, queueStore);
    }

    private LearningEvent processingEvent(String correlationId) {
        return LearningEvent.builder()
                .status(LearningEventStatus.PROCESSING)
                .correlationId(correlationId)
                .build();
    }
}
