package com.example.english_app.service.notification;

import com.example.english_app.entity.enums.OutboxEventStatus;
import com.example.english_app.entity.notification.NotificationOutboxEvent;
import com.example.english_app.repository.notification.NotificationOutboxRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationOutboxServiceTest {

    private final NotificationOutboxRepository outboxRepository = mock(NotificationOutboxRepository.class);
    private final NotificationOutboxService service = new NotificationOutboxService(outboxRepository,
            mock(UserRepository.class), mock(ApplicationEventPublisher.class));

    @Test
    void keepsWhereTheNotificationLeads() {
        service.enqueue(7L, com.example.english_app.entity.enums.NotificationType.ASSIGNMENT, "Bài nộp mới", "Lan đã nộp bài",
                "submission-received:5:x", new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode()
                        .put("route", "SUBMISSION").put("submissionId", 5));

        ArgumentCaptor<NotificationOutboxEvent> saved = ArgumentCaptor.forClass(NotificationOutboxEvent.class);
        verify(outboxRepository).save(saved.capture());
        assertEquals("SUBMISSION", saved.getValue().getTarget().path("route").asText());
        assertEquals(5, saved.getValue().getTarget().path("submissionId").asInt());
    }

    @Test
    void claimsWithTheAppClockSoTheDbSessionTimeZoneDoesNotDelayEvents() {
        NotificationOutboxEvent event = NotificationOutboxEvent.builder().id(1L).status(OutboxEventStatus.PENDING).build();
        when(outboxRepository.lockDispatchableEvents(eq(1), any(), any())).thenReturn(List.of(event));
        LocalDateTime before = LocalDateTime.now();

        List<NotificationOutboxEvent> claimed = service.claimBatch(1);

        ArgumentCaptor<LocalDateTime> now = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> staleBefore = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(outboxRepository).lockDispatchableEvents(eq(1), now.capture(), staleBefore.capture());
        assertTrue(!now.getValue().isBefore(before) && !now.getValue().isAfter(LocalDateTime.now()));
        assertEquals(Duration.ofMinutes(5), Duration.between(staleBefore.getValue(), now.getValue()));
        assertEquals(OutboxEventStatus.PROCESSING, claimed.getFirst().getStatus());
        assertNotNull(claimed.getFirst().getClaimToken());
    }
}
