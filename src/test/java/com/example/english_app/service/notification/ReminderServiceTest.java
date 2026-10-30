package com.example.english_app.service.notification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReminderServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 24);

    private final StudentStatRepository stats = mock(StudentStatRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final LearningEventRepository learningEvents = mock(LearningEventRepository.class);
    private final PlanAccessService planAccess = mock(PlanAccessService.class);
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private final ReminderService service = new ReminderService(
            stats, assignments, learningEvents, planAccess, outbox);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "minStreak", (short) 3);
        ReflectionTestUtils.setField(service, "lookaheadHours", 24);
        ReflectionTestUtils.setField(service, "finalTestReminderAfterDays", 3);
    }

    @Test
    void remindsStreaksThatEndTonightOncePerDay() {
        when(stats.findStreaksAtRisk((short) 3, TODAY.minusDays(1), TODAY)).thenReturn(List.of(
                StudentStat.builder()
                        .student(User.builder().id(7L).build())
                        .currentStreak((short) 12)
                        .lastActivityDate(TODAY.minusDays(1))
                        .build()));

        assertThat(service.remindStreaks(TODAY)).isEqualTo(1);

        verify(outbox).enqueue(eq(7L), eq(NotificationType.STREAK_REMINDER), eq("🔥 Đừng để mất chuỗi 12 ngày!"),
                anyString(), eq("streak-reminder:7:2026-10-24"),
                argThat(target -> "TODAY_PLAN".equals(target.path("route").asText())));
    }

    @Test
    void remindsDueAssignmentsKeyedByTheirDeadline() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 24, 9, 0);
        LocalDateTime deadline = LocalDateTime.of(2026, 10, 24, 20, 0);
        when(assignments.findDueReminders(now, now.plusHours(24))).thenReturn(List.of(
                new AssignmentRepository.DueReminder(3L, "Unit 3", deadline, 10L, PlanName.BASIC, 7L),
                new AssignmentRepository.DueReminder(3L, "Unit 3", deadline, 10L, PlanName.PREMIUM, 8L)));
        when(planAccess.currentPlans(List.of(7L, 8L))).thenReturn(Map.of(
                7L, PlanName.BASIC,
                8L, PlanName.BASIC));

        assertThat(service.remindDueAssignments(now)).isEqualTo(1);

        verify(outbox).enqueue(eq(7L), eq(NotificationType.ASSIGNMENT_DUE), eq("Bài tập sắp hết hạn"),
                argThat(body -> body.contains("20:00 24/10/2026")), eq("assignment-due:3:7:" + deadline),
                argThat(target -> "ASSIGNMENT".equals(target.path("route").asText())
                        && target.path("assignmentId").asLong() == 3L));
        verify(outbox, never()).enqueue(eq(8L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void remindsFinalTestThreeDaysAfterRoadmapCompletionKeyedByStudentAndVersion() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 30, 10, 0);
        when(learningEvents.findFinalTestReminders(now.minusDays(3))).thenReturn(List.of(
                new LearningEventRepository.FinalTestReminder(7L, 2)));

        assertThat(service.remindFinalTests(now)).isEqualTo(1);

        verify(outbox).enqueue(
                eq(7L),
                eq(NotificationType.SYSTEM),
                eq("Bạn chưa làm bài kiểm tra cuối khóa"),
                anyString(),
                eq("final-test-reminder:7:2"),
                argThat(target -> "FINAL_TEST".equals(target.path("route").asText())));
    }

    @Test
    void streakAndFinalTestRemindersRespectScheduleAndFeatureFlags() {
        ReflectionTestUtils.setField(service, "streakEnabled", true);
        ReflectionTestUtils.setField(service, "assignmentDueEnabled", false);
        ReflectionTestUtils.setField(service, "finalTestEnabled", false);
        ReflectionTestUtils.setField(service, "streakHour",
                (LocalDateTime.now(AppTimeZone.ZONE).getHour() + 1) % 24);

        service.run();

        verify(stats, never()).findStreaksAtRisk(anyShort(), any(), any());
        verify(learningEvents, never()).findFinalTestReminders(any());
        verify(outbox, never()).enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any());
    }
}
