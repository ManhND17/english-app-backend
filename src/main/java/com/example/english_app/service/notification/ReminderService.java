package com.example.english_app.service.notification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import com.example.english_app.util.StreakCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderService {

    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final StudentStatRepository studentStatRepository;
    private final AssignmentRepository assignmentRepository;
    private final LearningEventRepository learningEventRepository;
    private final PlanAccessService planAccessService;
    private final NotificationOutboxService notificationOutboxService;

    @Value("${reminders.streak.enabled:true}")
    private boolean streakEnabled;
    @Value("${reminders.streak.hour:20}")
    private int streakHour;
    @Value("${reminders.streak.min-streak:3}")
    private short minStreak;
    @Value("${reminders.assignment-due.enabled:true}")
    private boolean assignmentDueEnabled;
    @Value("${reminders.assignment-due.lookahead-hours:24}")
    private int lookaheadHours;
    @Value("${reminders.final-test.enabled:true}")
    private boolean finalTestEnabled;
    @Value("${final-test.reminder-after-days:3}")
    private int finalTestReminderAfterDays;

    @Scheduled(cron = "${reminders.cron:0 0 * * * *}", zone = AppTimeZone.ID)
    public void run() {
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        int streaks = streakEnabled && now.getHour() == streakHour ? remindStreaks(now.toLocalDate()) : 0;
        int due = assignmentDueEnabled ? remindDueAssignments(now) : 0;
        int finalTests = finalTestEnabled ? remindFinalTests(now) : 0;
        if (streaks + due + finalTests > 0) {
            log.info("Reminders queued: {} streak, {} assignment due, {} final test", streaks, due, finalTests);
        }
    }

    int remindStreaks(LocalDate today) {
        int sent = 0;
        for (StudentStat stat : studentStatRepository.findStreaksAtRisk(minStreak, today.minusDays(1), today)) {
            Long studentId = stat.getStudent().getId();
            notificationOutboxService.enqueue(studentId, NotificationType.STREAK_REMINDER,
                    "🔥 Đừng để mất chuỗi " + StreakCalculator.activeStreak(stat, today) + " ngày!",
                    "Hôm nay bạn chưa học. Dành vài phút ôn từ vựng hoặc chơi mini-game để giữ chuỗi nhé.",
                    "streak-reminder:" + studentId + ":" + today,
                    NotificationOutboxService.target("TODAY_PLAN"));
            sent++;
        }
        return sent;
    }

    int remindDueAssignments(LocalDateTime now) {
        int sent = 0;
        List<AssignmentRepository.DueReminder> dues = assignmentRepository.findDueReminders(now, now.plusHours(lookaheadHours));
        Map<Long, PlanName> plans = planAccessService.currentPlans(
                dues.stream().map(AssignmentRepository.DueReminder::studentId).distinct().toList());
        for (AssignmentRepository.DueReminder due : dues) {
            if (!plans.getOrDefault(due.studentId(), PlanName.BASIC).covers(due.requiredPlan())) continue;
            // Including deadlineAt in the key allows re-reminding if a teacher extends the deadline.
            notificationOutboxService.enqueue(due.studentId(), NotificationType.ASSIGNMENT_DUE,
                    "Bài tập sắp hết hạn",
                    "Bài tập \"" + due.title() + "\" hết hạn lúc " + due.deadlineAt().format(DEADLINE) + ", bạn chưa nộp.",
                    "assignment-due:" + due.assignmentId() + ":" + due.studentId() + ":" + due.deadlineAt(),
                    NotificationOutboxService.target("ASSIGNMENT", "courseId", due.courseId(),
                            "assignmentId", due.assignmentId()));
            sent++;
        }
        return sent;
    }

    int remindFinalTests(LocalDateTime now) {
        int sent = 0;
        LocalDateTime completedBefore = now.minusDays(finalTestReminderAfterDays);
        for (LearningEventRepository.FinalTestReminder reminder : learningEventRepository.findFinalTestReminders(completedBefore)) {
            notificationOutboxService.enqueue(
                    reminder.studentId(),
                    NotificationType.SYSTEM,
                    "Bạn chưa làm bài kiểm tra cuối khóa",
                    "Bạn đã hoàn thành lộ trình học tập. Làm bài kiểm tra cuối khóa để xem tiến bộ và bắt đầu lộ trình tiếp theo nhé!",
                    "final-test-reminder:" + reminder.studentId() + ":" + reminder.roadmapVersion(),
                    NotificationOutboxService.target("FINAL_TEST"));
            sent++;
        }
        return sent;
    }
}
