package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearnerMilestoneStore;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MilestoneConsumerTest {

    private final LearnerProfileRepository profiles = mock(LearnerProfileRepository.class);
    private final LearnerSkillStateRepository skills = mock(LearnerSkillStateRepository.class);
    private final StudentStatRepository stats = mock(StudentStatRepository.class);
    private final LearnerMilestoneStore store = mock(LearnerMilestoneStore.class);
    private final NotificationOutboxService notifications = mock(NotificationOutboxService.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final MilestoneConsumer consumer = new MilestoneConsumer(
            profiles, skills, stats, new MilestoneDetector(mapper), store,
            new MilestoneCatalog(), notifications, mapper);

    @BeforeEach
    void state() {
        when(profiles.findById(7L)).thenReturn(Optional.of(
                LearnerProfile.builder().studentId(7L).totalActivities(50).build()));
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder()
                .studentId(7L).currentStreak((short) 14)
                .lastActivityDate(LocalDate.now(AppTimeZone.ZONE)).build()));
        when(skills.findByStudentIdOrderBySkillAsc(7L)).thenReturn(List.of(
                LearnerSkillState.builder().skill(LearnerSkill.VOCABULARY)
                        .source(LearnerEvidenceSource.PRACTICE).mastery(new BigDecimal("80")).build(),
                LearnerSkillState.builder().skill(LearnerSkill.READING)
                        .source(LearnerEvidenceSource.PLACEMENT).mastery(new BigDecimal("90")).build()));
    }

    @Test
    void storesAllNewMilestonesButSendsOnlyTheHighestPriorityNotification() {
        when(store.insertIfAbsent(eq(7L), any(), anyString(), any(), anyString(), any()))
                .thenReturn(true);

        consumer.apply(event(LearningEventType.VOCAB_ROUND_COMPLETED));

        verify(store, times(6)).insertIfAbsent(
                eq(7L), any(), anyString(), any(), anyString(), any());
        verify(store, never()).insertIfAbsent(
                eq(7L), eq(MilestoneType.SKILL_MASTERY), eq("READING:60"), any(), anyString(), any());
        verify(notifications).enqueue(
                eq(7L), eq(NotificationType.SYSTEM), eq("🔥 Chuỗi 14 ngày!"), anyString(),
                eq("milestone:7:STREAK:14"));
    }

    @Test
    void replayThatInsertsNothingSendsNoNotification() {
        when(store.insertIfAbsent(eq(7L), any(), anyString(), any(), anyString(), any()))
                .thenReturn(false);

        consumer.apply(event(LearningEventType.VOCAB_ROUND_COMPLETED));

        verify(notifications, never()).enqueue(any(), any(), anyString(), anyString(), anyString());
        verify(notifications, never()).enqueue(any(), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void roadmapWeekCompletionUsesItsPayloadAndDoesNotNeedALearnerProfileRead() {
        when(store.insertIfAbsent(eq(7L), any(), anyString(), any(), anyString(), any()))
                .thenReturn(true);
        LearningEvent event = event(LearningEventType.ROADMAP_WEEK_COMPLETED);
        event.setPayload(mapper.createObjectNode().put("roadmapVersion", 2).put("weekNumber", 3));

        consumer.apply(event);

        verify(store).insertIfAbsent(
                eq(7L), eq(MilestoneType.ROADMAP_WEEK), eq("2:3"), any(), anyString(), any());
        verify(notifications).enqueue(
                eq(7L), eq(NotificationType.SYSTEM), eq("Hoàn thành chặng 3"), anyString(),
                eq("milestone:7:ROADMAP_WEEK:2:3"));
        verify(profiles, never()).findById(any());
    }

    @Test
    void roadmapCompletionSendsSingleFinalTestNotificationWithRouteTarget() {
        when(store.insertIfAbsent(eq(7L), any(), anyString(), any(), anyString(), any()))
                .thenReturn(true);
        LearningEvent event = event(LearningEventType.ROADMAP_COMPLETED);
        event.setPayload(mapper.createObjectNode().put("roadmapVersion", 2));

        consumer.apply(event);

        verify(store).insertIfAbsent(
                eq(7L), eq(MilestoneType.ROADMAP), eq("2"), any(), anyString(), any());
        verify(notifications).enqueue(
                eq(7L),
                eq(NotificationType.SYSTEM),
                eq("🎉 Hoàn thành lộ trình! Làm bài kiểm tra cuối khóa để xem bạn tiến bộ thế nào"),
                anyString(),
                eq("milestone:7:ROADMAP:2"),
                argThat(target -> target != null && "FINAL_TEST".equals(target.path("route").asText())));
        verify(notifications, never()).enqueue(any(), any(), anyString(), anyString(), anyString());
    }

    private LearningEvent event(LearningEventType type) {
        return LearningEvent.builder()
                .eventId(UUID.randomUUID())
                .studentId(7L)
                .eventType(type)
                .payload(mapper.createObjectNode())
                .occurredAt(LocalDateTime.now())
                .build();
    }
}
