package com.example.english_app.service.course;

import com.example.english_app.dto.response.course.TeacherDashboardResponses.AgendaItemType;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.repository.course.AssignmentExtensionRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.CourseReviewRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.service.course.TeacherDashboardService.Scope;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TeacherAgendaScheduleTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final AssignmentSubmissionRepository submissions = mock(AssignmentSubmissionRepository.class);
    private final CourseWeekActivityRepository activities = mock(CourseWeekActivityRepository.class);
    private final TeacherAgendaService service = new TeacherAgendaService(assignments, submissions,
            mock(AssignmentExtensionRepository.class), mock(CourseReviewRepository.class), activities);

    private final Course course = Course.builder().id(10L).name("IELTS").build();
    private final Scope scope = new Scope(List.of(course), List.of(10L), List.of());

    @Test
    void weekListsPublishedLiveSessionsIncludingCancelledOnesAndDeadlinesInTimeOrder() {
        CourseWeekActivity cancelled = live(7L, LocalDateTime.of(2026, 12, 1, 20, 0), CourseLiveStatus.CANCELLED);
        CourseWeekActivity planned = live(8L, LocalDateTime.of(2026, 12, 4, 19, 0), CourseLiveStatus.SCHEDULED);
        when(activities.findLiveSessionsStartingBetween(List.of(10L), MONDAY.atStartOfDay(),
                MONDAY.plusDays(7).atStartOfDay())).thenReturn(List.of(cancelled, planned));
        Assignment essay = Assignment.builder().id(30L).course(course).title("Essay")
                .deadlineAt(LocalDateTime.of(2026, 12, 2, 23, 59)).build();
        when(assignments.findByCourseIdInAndDeadlineAtBetween(eq(List.of(10L)), eq(MONDAY.atStartOfDay()), any()))
                .thenReturn(List.of(essay));
        when(submissions.findSubmitters(any())).thenReturn(List.of());

        WeekSchedule week = service.schedule(scope, MONDAY);

        assertThat(week.from()).isEqualTo(MONDAY);
        assertThat(week.to()).isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(week.items()).extracting(item -> item.type() + ":" + item.refId())
                .containsExactly("LIVE_SESSION:7", "DEADLINE:30", "LIVE_SESSION:8");
        assertThat(week.items().get(0).liveStatus()).isEqualTo(CourseLiveStatus.CANCELLED);
        assertThat(week.items().get(1).type()).isEqualTo(AgendaItemType.DEADLINE);
    }

    @Test
    void withoutADateTheWeekStartsOnThisMonday() {
        WeekSchedule week = service.liveSchedule(List.of(10L), null);

        assertThat(week.from().getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        verify(activities).findLiveSessionsStartingBetween(List.of(10L), week.from().atStartOfDay(),
                week.from().plusDays(7).atStartOfDay());
    }

    @Test
    void teacherWithoutCoursesGetsAnEmptyWeek() {
        WeekSchedule week = service.schedule(new Scope(List.of(), List.of(), List.of()), MONDAY);

        assertThat(week.items()).isEmpty();
        verifyNoInteractions(activities, assignments);
    }

    private CourseWeekActivity live(Long id, LocalDateTime startsAt, CourseLiveStatus status) {
        return CourseWeekActivity.builder().id(id).title("Live " + id)
                .activityType(CourseActivityType.LIVE_SESSION).liveStatus(status)
                .liveDurationMinutes((short) 60).exactStartsAt(startsAt)
                .week(CourseWeek.builder().id(3L).course(course).build()).build();
    }
}
