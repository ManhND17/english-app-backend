package com.example.english_app.service.course;

import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveSessionConflictGuardTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 18, 19, 0);
    private static final LocalDateTime END = START.plusMinutes(60);

    @Mock private CourseWeekActivityRepository repository;
    @InjectMocks private LiveSessionConflictGuard guard;

    private User teacher;
    private Course course;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(5L).role(Role.TEACHER).build();
        course = Course.builder().id(10L).name("IELTS").teacher(teacher).build();
    }

    @Test
    void locksByTeacherSoTheirOtherCoursesWaitToo() {
        guard.lockSchedule(course);

        verify(repository).lockLiveSchedule("live-schedule-teacher", 5L);
    }

    @Test
    void courseWithoutTeacherLocksItself() {
        guard.lockSchedule(Course.builder().id(10L).build());

        verify(repository).lockLiveSchedule("live-schedule-course", 10L);
    }

    @Test
    void clashInsideTheCourseNamesTheOtherSession() {
        when(repository.findConflictingLiveSessionsInCourse(10L, START, END, 7L))
                .thenReturn(List.of(session(8L, "Speaking club", course)));

        assertThatThrownBy(() -> guard.requireNoConflict(course, 7L, START, END))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Speaking club")
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.COURSE_SCHEDULE_CONFLICT);
    }

    @Test
    void clashWithTheTeachersOtherCourseNamesThatCourse() {
        Course other = Course.builder().id(11L).name("TOEIC").teacher(teacher).build();
        when(repository.findConflictingLiveSessionsInCourse(10L, START, END, 7L)).thenReturn(List.of());
        when(repository.findConflictingLiveSessionsForTeacher(5L, 10L, START, END, 7L))
                .thenReturn(List.of(session(9L, "Mock test", other)));

        assertThatThrownBy(() -> guard.requireNoConflict(course, 7L, START, END))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("TOEIC")
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.TEACHER_SCHEDULE_CONFLICT);
    }

    @Test
    void cancelledAndNonLiveActivitiesAreNotChecked() {
        CourseWeekActivity cancelled = session(1L, "Cancelled", course);
        cancelled.setLiveStatus(CourseLiveStatus.CANCELLED);
        CourseWeekActivity lesson = CourseWeekActivity.builder().id(2L)
                .activityType(CourseActivityType.VOCABULARY).build();

        guard.requireNoConflicts(course, List.of(cancelled, lesson));

        verifyNoInteractions(repository);
    }

    @Test
    void newTeacherMustBeFreeForEveryUpcomingSession() {
        User next = User.builder().id(6L).role(Role.TEACHER).build();
        CourseWeekActivity upcoming = session(7L, "Live 1", course);
        when(repository.findUpcomingLiveSessionsInCourse(eq(10L), any())).thenReturn(List.of(upcoming));
        when(repository.findConflictingLiveSessionsForTeacher(6L, 10L, START, END, 7L))
                .thenReturn(List.of(session(9L, "Mock test", Course.builder().id(12L).name("TOEIC").build())));

        assertThatThrownBy(() -> guard.requireTeacherCanTakeOver(next, course))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.TEACHER_SCHEDULE_CONFLICT);
        verify(repository, never()).findConflictingLiveSessionsForTeacher(eq(5L), anyLong(), any(), any(), any());
    }

    @Test
    void sessionWithoutTimesIsNotChecked() {
        guard.requireNoConflict(course, 7L, null, END);

        verifyNoInteractions(repository);
        assertThat(course.getTeacher()).isEqualTo(teacher);
    }

    private CourseWeekActivity session(Long id, String title, Course owner) {
        CourseWeek week = CourseWeek.builder().id(id + 100).course(owner).build();
        return CourseWeekActivity.builder().id(id).week(week).title(title)
                .activityType(CourseActivityType.LIVE_SESSION).liveStatus(CourseLiveStatus.SCHEDULED)
                .exactStartsAt(START).exactEndsAt(END).build();
    }
}
