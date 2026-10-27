package com.example.english_app.service.notification;

import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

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
    private final PlanAccessService planAccess = mock(PlanAccessService.class);
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private final ReminderService service = new ReminderService(stats, assignments, planAccess, outbox);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "minStreak", (short) 3);
        ReflectionTestUtils.setField(service, "lookaheadHours", 24);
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
        when(planAccess.canAttend(7L, PlanName.BASIC)).thenReturn(true);
        when(planAccess.canAttend(8L, PlanName.PREMIUM)).thenReturn(false);

        assertThat(service.remindDueAssignments(now)).isEqualTo(1);

        verify(outbox).enqueue(eq(7L), eq(NotificationType.ASSIGNMENT_DUE), eq("Bài tập sắp hết hạn"),
                argThat(body -> body.contains("20:00 24/10/2026")), eq("assignment-due:3:7:" + deadline),
                argThat(target -> "ASSIGNMENT".equals(target.path("route").asText())
                        && target.path("assignmentId").asLong() == 3L));
        verify(outbox, never()).enqueue(eq(8L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void streakRemindersWaitForTheirHour() {
        ReflectionTestUtils.setField(service, "streakEnabled", true);
        ReflectionTestUtils.setField(service, "assignmentDueEnabled", false);
        ReflectionTestUtils.setField(service, "streakHour", (LocalDateTime.now(com.example.english_app.config.AppTimeZone.ZONE).getHour() + 1) % 24);

        service.run();

        verify(stats, never()).findStreaksAtRisk(anyShort(), any(), any());
        verify(outbox, never()).enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any());
    }
}
