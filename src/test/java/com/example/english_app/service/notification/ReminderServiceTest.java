package com.example.english_app.service.notification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
    private final OnboardingRepository onboardings = mock(OnboardingRepository.class);
    private final RoadmapProgressService roadmapProgress = mock(RoadmapProgressService.class);
    private final ReminderService service = new ReminderService(
            stats, assignments, learningEvents, planAccess, outbox, onboardings, roadmapProgress);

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
    void roadmapReminderNamesWhatIsLeftOfTodaysRoadmapDay() {
        RoadmapModuleDay words = RoadmapModuleDay.builder().dayNumber(3).contentItemIds(List.of(1L, 2L, 3L))
                .completed(false).remainingContentItemIds(List.of(2L, 3L)).build();
        RoadmapModuleDay phonemes = RoadmapModuleDay.builder().dayNumber(3).contentItemIds(List.of(9L))
                .completed(false).build();
        RoadmapModuleDay doneGrammar = RoadmapModuleDay.builder().dayNumber(3).contentItemIds(List.of(5L))
                .completed(true).build();
        RoadmapProgressResponse progress = RoadmapProgressResponse.builder()
                .currentWeek(2)
                .currentDay(3)
                .milestones(List.of(RoadmapMilestone.builder().weekNumber(2).modules(List.of(
                        RoadmapModule.builder().type("VOCABULARY").days(List.of(words)).build(),
                        RoadmapModule.builder().type("IPA_PRONUNCIATION").days(List.of(phonemes)).build(),
                        RoadmapModule.builder().type("GRAMMAR").days(List.of(doneGrammar)).build())).build()))
                .build();

        assertThat(ReminderService.roadmapDayMessage(progress))
                .isEqualTo("Chặng 2 · Ngày 3: 2 từ mới, 1 âm. Mở kế hoạch hôm nay để học tiếp nhé!");
    }

    @Test
    void roadmapReminderSkipsAFinishedRoadmap() {
        assertThat(ReminderService.roadmapDayMessage(RoadmapProgressResponse.builder().completed(true).build()))
                .isNull();
    }

    @Test
    void roadmapRemindersGoToLearnersWhoseReminderHourIsNow() {
        ReflectionTestUtils.setField(service, "roadmapDayDefaultHour", 19);
        LocalDateTime now = LocalDateTime.of(2026, 10, 24, 19, 0);
        StudentOnboarding onboarding = StudentOnboarding.builder().student(User.builder().id(7L).build()).build();
        when(onboardings.findRoadmapReminders(LocalTime.of(19, 0), LocalTime.of(20, 0), true, TODAY))
                .thenReturn(List.of(onboarding));
        RoadmapModuleDay words = RoadmapModuleDay.builder().dayNumber(1).contentItemIds(List.of(1L))
                .completed(false).build();
        when(roadmapProgress.compute(onboarding)).thenReturn(new RoadmapProgressService.RoadmapProgressResult(
                null, RoadmapProgressResponse.builder().currentWeek(1).currentDay(1)
                        .milestones(List.of(RoadmapMilestone.builder().weekNumber(1).modules(List.of(
                                RoadmapModule.builder().type("VOCABULARY").days(List.of(words)).build())).build()))
                        .build()));

        assertThat(service.remindRoadmapDays(now)).isEqualTo(1);

        verify(outbox).enqueue(eq(7L), eq(NotificationType.SYSTEM), anyString(), anyString(),
                eq("roadmap-day-reminder:7:2026-10-24"),
                argThat(target -> "TODAY_PLAN".equals(target.path("route").asText())));
    }

    @Test
    void streakAndFinalTestRemindersRespectScheduleAndFeatureFlags() {
        ReflectionTestUtils.setField(service, "streakEnabled", true);
        ReflectionTestUtils.setField(service, "assignmentDueEnabled", false);
        ReflectionTestUtils.setField(service, "finalTestEnabled", false);
        ReflectionTestUtils.setField(service, "roadmapDayEnabled", false);
        ReflectionTestUtils.setField(service, "streakHour",
                (LocalDateTime.now(AppTimeZone.ZONE).getHour() + 1) % 24);

        service.run();

        verify(stats, never()).findStreaksAtRisk(anyShort(), any(), any());
        verify(learningEvents, never()).findFinalTestReminders(any());
        verify(outbox, never()).enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any());
    }
}
