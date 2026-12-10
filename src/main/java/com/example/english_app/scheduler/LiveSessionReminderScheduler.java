package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.CourseProperties;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseStudent;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class LiveSessionReminderScheduler {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final NotificationOutboxService notificationOutboxService;
    private final CourseProperties courseProperties;

    @Scheduled(cron = "${course.live.remind-cron:0 */5 * * * *}", zone = AppTimeZone.ID)
    @Transactional
    public void remindUpcomingLiveSessions() {
        remindUpcomingLiveSessions(AppTimeZone.now());
    }

    void remindUpcomingLiveSessions(LocalDateTime now) {
        List<CourseWeekActivity> sessions = courseWeekActivityRepository
                .findLiveSessionsToRemind(now, now.plus(courseProperties.getLive().getRemindBefore()));
        int queued = 0;
        for (CourseWeekActivity session : sessions) {
            queued += remind(session);
        }
        if (queued > 0) {
            log.info("Queued {} live session reminders for {} sessions", queued, sessions.size());
        }
    }

    private int remind(CourseWeekActivity session) {
        Course course = session.getWeek().getCourse();
        String time = session.getExactStartsAt().format(TIME_FORMAT);
        JsonNode target = NotificationOutboxService.target("COURSE", course.getId().toString());
        int queued = 0;

        String studentBody = String.format("Buổi học '%s' của khóa học %s sẽ bắt đầu lúc %s. Hãy chuẩn bị vào học nhé!",
                session.getTitle(), course.getName(), time);
        for (CourseStudent enrollment : courseStudentRepository
                .findByCourseIdAndStatus(course.getId(), CourseStudentStatus.ACTIVE)) {
            Long studentId = enrollment.getStudent().getId();
            if (notificationOutboxService.enqueue(studentId, NotificationType.SYSTEM,
                    "Buổi học trực tuyến sắp bắt đầu!", studentBody, key(session, studentId), target)) {
                queued++;
            }
        }

        Long teacherId = course.getTeacher().getId();
        String teacherBody = String.format("Buổi dạy '%s' của khóa học %s bắt đầu lúc %s.",
                session.getTitle(), course.getName(), time);
        if (notificationOutboxService.enqueue(teacherId, NotificationType.SYSTEM,
                "Sắp đến giờ dạy trực tuyến", teacherBody, key(session, teacherId), target)) {
            queued++;
        }
        return queued;
    }

    /** Includes the start time, so a session moved to another time is reminded again. */
    private static String key(CourseWeekActivity session, Long userId) {
        return "live-session-remind:" + session.getId() + ":" + userId + ":" + session.getExactStartsAt();
    }
}
