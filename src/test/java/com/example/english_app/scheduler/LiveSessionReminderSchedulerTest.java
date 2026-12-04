package com.example.english_app.scheduler;

import com.example.english_app.config.CourseProperties;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseStudent;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LiveSessionReminderSchedulerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 18, 30);

    private final CourseWeekActivityRepository activities = mock(CourseWeekActivityRepository.class);
    private final CourseStudentRepository enrollments = mock(CourseStudentRepository.class);
    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);
    private LiveSessionReminderScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new LiveSessionReminderScheduler(activities, enrollments, outbox, new CourseProperties());
    }

    @Test
    void remindsEveryActiveStudentAndTheTeacherHalfAnHourAhead() {
        User teacher = User.builder().id(5L).role(Role.TEACHER).build();
        Course course = Course.builder().id(10L).name("IELTS").teacher(teacher).build();
        CourseWeekActivity session = CourseWeekActivity.builder().id(7L).title("Reading")
                .activityType(CourseActivityType.LIVE_SESSION)
                .week(CourseWeek.builder().id(3L).course(course).build())
                .exactStartsAt(LocalDateTime.of(2026, 12, 4, 19, 0)).build();
        when(activities.findLiveSessionsToRemind(NOW, NOW.plusMinutes(30))).thenReturn(List.of(session));
        when(enrollments.findByCourseIdAndStatus(10L, CourseStudentStatus.ACTIVE)).thenReturn(List.of(
                CourseStudent.builder().student(User.builder().id(21L).build()).build(),
                CourseStudent.builder().student(User.builder().id(22L).build()).build()));

        scheduler.remindUpcomingLiveSessions(NOW);

        verify(outbox).enqueue(eq(21L), eq(NotificationType.SYSTEM), anyString(), contains("19:00"),
                eq("live-session-remind:7:21:2026-12-04T19:00"), any());
        verify(outbox).enqueue(eq(22L), eq(NotificationType.SYSTEM), anyString(), anyString(),
                eq("live-session-remind:7:22:2026-12-04T19:00"), any());
        verify(outbox).enqueue(eq(5L), eq(NotificationType.SYSTEM), eq("Sắp đến giờ dạy trực tuyến"), contains("Reading"),
                eq("live-session-remind:7:5:2026-12-04T19:00"), any());
    }

    @Test
    void nothingStartingSoonSendsNothing() {
        when(activities.findLiveSessionsToRemind(NOW, NOW.plusMinutes(30))).thenReturn(List.of());

        scheduler.remindUpcomingLiveSessions(NOW);

        verify(outbox, never()).enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any());
    }
}
