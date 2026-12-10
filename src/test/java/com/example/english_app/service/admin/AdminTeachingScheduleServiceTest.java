package com.example.english_app.service.admin;

import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse;
import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse.DayLoad;
import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse.TeacherLoad;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.course.TeacherAgendaService;
import com.example.english_app.service.course.TeacherDashboardService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminTeachingScheduleServiceTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

    private final UserRepository users = mock(UserRepository.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final CourseWeekActivityRepository activities = mock(CourseWeekActivityRepository.class);
    private final TeacherDashboardService dashboard = mock(TeacherDashboardService.class);
    private final TeacherAgendaService agenda = mock(TeacherAgendaService.class);
    private final AdminTeachingScheduleService service =
            new AdminTeachingScheduleService(users, courses, activities, dashboard, agenda);

    private final User busy = teacher(1L, "Lan");
    private final User idle = teacher(2L, "Minh");
    private final Course ielts = course(10L, busy, CourseStatus.IN_PROGRESS);
    private final Course toeic = course(11L, busy, CourseStatus.ENROLLING);
    private final Course ended = course(12L, busy, CourseStatus.ENDED);

    @Test
    void sumsEachTeachersSessionsByDayAndCountsOverlapsButNotCancelledOnes() {
        when(users.findActiveByRole(Role.TEACHER)).thenReturn(List.of(busy, idle));
        when(courses.findAllByIsActiveTrue()).thenReturn(List.of(ielts, toeic, ended));
        when(activities.findLiveSessionsStartingBetween(any(), any(), any())).thenReturn(List.of(
                live(ielts, LocalDateTime.of(2026, 12, 1, 19, 0), (short) 90, CourseLiveStatus.SCHEDULED),
                live(toeic, LocalDateTime.of(2026, 12, 1, 20, 0), null, CourseLiveStatus.SCHEDULED),
                live(toeic, LocalDateTime.of(2026, 12, 1, 19, 30), (short) 60, CourseLiveStatus.CANCELLED),
                live(ielts, LocalDateTime.of(2026, 12, 3, 8, 0), (short) 60, CourseLiveStatus.SCHEDULED)));

        AdminTeachingScheduleResponse week = service.week(MONDAY);

        assertThat(week.to()).isEqualTo(LocalDate.of(2026, 12, 6));
        TeacherLoad lan = week.teachers().get(0);
        assertThat(lan.runningCourses()).isEqualTo(2);
        assertThat(lan.sessions()).isEqualTo(3);
        assertThat(lan.minutes()).isEqualTo(210);
        assertThat(lan.clashes()).isEqualTo(1);
        assertThat(lan.days()).extracting(DayLoad::sessions).containsExactly(0, 2, 0, 1, 0, 0, 0);
        assertThat(lan.days().get(1).minutes()).isEqualTo(150);
    }

    @Test
    void teacherWithoutCoursesIsListedWithAnEmptyWeek() {
        when(users.findActiveByRole(Role.TEACHER)).thenReturn(List.of(idle));
        when(courses.findAllByIsActiveTrue()).thenReturn(List.of());

        TeacherLoad minh = service.week(MONDAY).teachers().get(0);

        assertThat(minh.sessions()).isZero();
        assertThat(minh.days()).hasSize(7).allSatisfy(day -> assertThat(day.minutes()).isZero());
        verifyNoInteractions(activities);
    }

    @Test
    void scheduleOfAUserWhoIsNotATeacherIsNotFound() {
        User student = User.builder().id(5L).role(Role.STUDENT).build();
        when(users.findById(5L)).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> service.teacherWeek(5L, MONDAY))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
        verifyNoInteractions(agenda);
    }

    private static User teacher(Long id, String name) {
        return User.builder().id(id).fullName(name).role(Role.TEACHER).build();
    }

    private static Course course(Long id, User teacher, CourseStatus status) {
        return Course.builder().id(id).name("Course " + id).teacher(teacher).status(status).build();
    }

    private static CourseWeekActivity live(Course course, LocalDateTime startsAt, Short minutes,
            CourseLiveStatus status) {
        return CourseWeekActivity.builder().activityType(CourseActivityType.LIVE_SESSION).liveStatus(status)
                .liveDurationMinutes(minutes).exactStartsAt(startsAt)
                .week(CourseWeek.builder().course(course).build()).build();
    }
}
