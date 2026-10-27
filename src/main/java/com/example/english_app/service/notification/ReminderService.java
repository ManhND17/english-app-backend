package com.example.english_app.service.notification;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.gamification.StudentStat;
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
import com.example.english_app.entity.enums.PlanName;
import java.util.List;
import java.util.Map;

/**
 * Automatic reminders, checked every hour: a student about to lose their study streak (once a day, at a set hour),
 * and a student who has not submitted an assignment due within the next hours. Each reminder carries an
 * idempotency key, so reruns, restarts and several app instances never send it twice.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderService {

    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final StudentStatRepository studentStatRepository;
    private final AssignmentRepository assignmentRepository;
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

    @Scheduled(cron = "${reminders.cron:0 0 * * * *}", zone = AppTimeZone.ID)
    public void run() {
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        int streaks = streakEnabled && now.getHour() == streakHour ? remindStreaks(now.toLocalDate()) : 0;
        int due = assignmentDueEnabled ? remindDueAssignments(now) : 0;
        if (streaks + due > 0) {
            log.info("Reminders queued: {} streak, {} assignment due", streaks, due);
        }
    }

    /** Students whose streak ends tonight: they studied yesterday and nothing today yet. */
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

    /**
     * Not-submitted assignments due within the lookahead. The deadline is part of the key, so moving it later
     * reminds the student again for the new one.
     */
    int remindDueAssignments(LocalDateTime now) {
        int sent = 0;
        List<AssignmentRepository.DueReminder> dues = assignmentRepository.findDueReminders(now, now.plusHours(lookaheadHours));
        // Every student's plan in one query; those whose plan no longer covers the course cannot open it.
        Map<Long, PlanName> plans = planAccessService.currentPlans(
                dues.stream().map(AssignmentRepository.DueReminder::studentId).distinct().toList());
        for (AssignmentRepository.DueReminder due : dues) {
            if (!plans.getOrDefault(due.studentId(), PlanName.BASIC).covers(due.requiredPlan())) continue;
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
}
