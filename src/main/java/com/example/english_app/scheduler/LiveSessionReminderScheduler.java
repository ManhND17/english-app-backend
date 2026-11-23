package com.example.english_app.scheduler;

import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.*;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class LiveSessionReminderScheduler {

    private final CourseRepository courseRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final NotificationOutboxService notificationOutboxService;

    @Scheduled(cron = "${classroom.live.remind-cron:0 */5 * * * *}")
    @Transactional
    public void remindUpcomingLiveSessions() {
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        LocalTime windowEnd = now.plusMinutes(20);

        int currentDayOfWeek = today.getDayOfWeek().getValue(); // 1 = Monday .. 7 = Sunday

        List<Course> proMaxCourses = courseRepository.findAll().stream()
                .filter(c -> c.getRequiredPlan() == PlanName.PRO_MAX
                        && Boolean.TRUE.equals(c.getIsActive())
                        && c.getStatus() != CourseStatus.ENDED)
                .toList();

        for (Course course : proMaxCourses) {
            List<CourseWeek> weeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(course.getId());

            for (CourseWeek week : weeks) {
                if (week.getStatus() != CourseWeekStatus.PUBLISHED) {
                    continue;
                }
                LocalDate weekStart = week.getStartDate();
                LocalDate weekEnd = weekStart.plusDays(6);

                if (!today.isBefore(weekStart) && !today.isAfter(weekEnd)) {
                    List<CourseWeekActivity> activities = courseWeekActivityRepository
                            .findByWeekIdOrderByDayOfWeekAscSortOrderAsc(week.getId());

                    for (CourseWeekActivity act : activities) {
                        if (act.getActivityType() == CourseActivityType.LIVE_SESSION
                                && act.getDayOfWeek() == currentDayOfWeek
                                && act.getLiveStartsAt() != null) {

                            LocalTime startsAt = act.getLiveStartsAt();
                            // Check if starting within 0..20 minutes
                            if (!startsAt.isBefore(now) && startsAt.isBefore(windowEnd)) {
                                sendRemindersForSession(course, act, today);
                            }
                        }
                    }
                }
            }
        }
    }

    private void sendRemindersForSession(Course course, CourseWeekActivity act, LocalDate today) {
        List<CourseStudent> activeStudents = courseStudentRepository
                .findByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE);

        String timeStr = act.getLiveStartsAt().toString().substring(0, 5);
        String title = "Buổi học trực tuyến sắp bắt đầu!";
        String body = String.format("Buổi học '%s' của khóa học %s sẽ bắt đầu lúc %s. Hãy chuẩn bị vào học nhé!",
                act.getTitle(), course.getName(), timeStr);

        for (CourseStudent cs : activeStudents) {
            String idempotencyKey = "live-session-remind:" + act.getId() + ":" + cs.getStudent().getId() + ":" + today;
            notificationOutboxService.enqueue(
                    cs.getStudent().getId(),
                    NotificationType.SYSTEM,
                    title,
                    body,
                    idempotencyKey,
                    NotificationOutboxService.target("COURSE", course.getId().toString())
            );
        }
    }
}
