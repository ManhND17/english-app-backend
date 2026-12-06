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
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.subscription.PlanAccessService;
import com.example.english_app.util.StreakCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
    private final OnboardingRepository onboardingRepository;
    private final RoadmapProgressService roadmapProgressService;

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
    @Value("${reminders.roadmap-day.enabled:true}")
    private boolean roadmapDayEnabled;
    /** Hour for learners who chose no reminder time; the others are reminded in the hour of their own time. */
    @Value("${reminders.roadmap-day.default-hour:19}")
    private int roadmapDayDefaultHour;

    @Scheduled(cron = "${reminders.cron:0 0 * * * *}", zone = AppTimeZone.ID)
    public void run() {
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        int streaks = streakEnabled && now.getHour() == streakHour ? remindStreaks(now.toLocalDate()) : 0;
        int due = assignmentDueEnabled ? remindDueAssignments(now) : 0;
        int finalTests = finalTestEnabled ? remindFinalTests(now) : 0;
        int roadmapDays = roadmapDayEnabled ? remindRoadmapDays(now) : 0;
        if (streaks + due + finalTests + roadmapDays > 0) {
            log.info("Reminders queued: {} streak, {} assignment due, {} final test, {} roadmap day",
                    streaks, due, finalTests, roadmapDays);
        }
    }

    /** Tells learners who have not studied today what today's roadmap day holds, at the hour they chose. */
    int remindRoadmapDays(LocalDateTime now) {
        LocalTime from = LocalTime.of(now.getHour(), 0);
        LocalTime to = now.getHour() == 23 ? LocalTime.MAX : from.plusHours(1);
        int sent = 0;
        for (StudentOnboarding onboarding : onboardingRepository.findRoadmapReminders(
                from, to, now.getHour() == roadmapDayDefaultHour, now.toLocalDate())) {
            Long studentId = onboarding.getStudent().getId();
            String body;
            try {
                body = roadmapDayMessage(roadmapProgressService.compute(onboarding).progress());
            } catch (RuntimeException e) {
                log.warn("Skipping roadmap reminder for student {}: {}", studentId, e.getMessage());
                continue;
            }
            if (body == null) continue;
            notificationOutboxService.enqueue(studentId, NotificationType.SYSTEM,
                    "📚 Bài học hôm nay đang chờ bạn",
                    body,
                    "roadmap-day-reminder:" + studentId + ":" + now.toLocalDate(),
                    NotificationOutboxService.target("TODAY_PLAN"));
            sent++;
        }
        return sent;
    }

    static String roadmapDayMessage(RoadmapProgressResponse progress) {
        if (progress == null || progress.isCompleted()) return null;
        if (progress.getPendingCheckpointWeek() != null) {
            return "Bạn đã học xong chặng " + progress.getPendingCheckpointWeek()
                    + ". Làm bài kiểm tra cuối chặng để mở chặng tiếp theo nhé!";
        }
        if (progress.getCurrentWeek() == null || progress.getCurrentDay() == null || progress.getMilestones() == null) {
            return null;
        }
        RoadmapMilestone stage = progress.getMilestones().stream()
                .filter(milestone -> Objects.equals(milestone.getWeekNumber(), progress.getCurrentWeek()))
                .findFirst()
                .orElse(null);
        if (stage == null || stage.getModules() == null) return null;
        List<String> parts = new ArrayList<>();
        for (RoadmapModule module : stage.getModules()) {
            if (module.getDays() == null) continue;
            for (RoadmapModuleDay day : module.getDays()) {
                if (day.getDayNumber() != progress.getCurrentDay() || Boolean.TRUE.equals(day.getCompleted())) continue;
                int left = day.getRemainingContentItemIds() == null
                        ? day.getContentItemIds().size()
                        : day.getRemainingContentItemIds().size();
                parts.add(switch (module.getType()) {
                    case "VOCABULARY" -> left + " từ mới";
                    case "IPA_PRONUNCIATION" -> left + " âm";
                    case "SPEAKING" -> left + " bài luyện nói";
                    case "READING" -> "bài Đọc";
                    case "LISTENING" -> "bài Nghe";
                    case "GRAMMAR" -> "bài Ngữ pháp";
                    default -> module.getTitle();
                });
            }
        }
        if (parts.isEmpty()) return null;
        return "Chặng " + progress.getCurrentWeek() + " · Ngày " + progress.getCurrentDay() + ": "
                + String.join(", ", parts) + ". Mở kế hoạch hôm nay để học tiếp nhé!";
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
