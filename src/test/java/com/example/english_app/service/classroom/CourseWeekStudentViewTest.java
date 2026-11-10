package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.dto.response.classroom.CourseWeekDetailResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentExtensionRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** The learner's roadmap: published weeks only, live link never exposed, per-user deadline resolved in batch. */
@ExtendWith(MockitoExtension.class)
class CourseWeekStudentViewTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentExtensionRepository assignmentExtensionRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private com.example.english_app.repository.classroom.CourseLiveAttendanceRepository courseLiveAttendanceRepository;

    @InjectMocks private CourseWeekService service;

    private Course course;
    private CourseWeek published;
    private CourseWeek draft;
    private final LocalDateTime now = LocalDateTime.now();

    @BeforeEach
    void setUp() {
        course = Course.builder().id(15L).build();
        published = CourseWeek.builder().id(45L).course(course).weekNumber((short) 1).status(CourseWeekStatus.PUBLISHED).build();
        draft = CourseWeek.builder().id(46L).course(course).weekNumber((short) 2).status(CourseWeekStatus.DRAFT).build();
        lenient().when(courseRepository.findById(15L)).thenReturn(Optional.of(course));
        lenient().when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(15L)).thenReturn(List.of(published, draft));
    }

    private CourseWeekActivity activity(long id, CourseActivityType type, Assignment assignment) {
        return CourseWeekActivity.builder().id(id).week(published).dayOfWeek((short) 2).activityType(type)
                .title("A" + id).assignment(assignment).liveMeetingUrl("https://meet.example.com/secret").build();
    }

    @Test
    void returnsOnlyPublishedWeeksAndNeverTheLiveMeetingUrl() {
        CourseWeekActivity live = activity(1L, CourseActivityType.LIVE_SESSION, null);
        when(courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List.of(45L)))
                .thenReturn(List.of(live));

        List<CourseWeekDetailResponse> result = service.getPublishedWeekDetailsForStudent(15L, 10L);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getWeek().getStatus()).isEqualTo(CourseWeekStatus.PUBLISHED);
        CourseWeekActivityResponse item = result.getFirst().getActivities().getFirst();
        assertThat(item.getLiveMeetingUrl()).isNull();
        assertThat(item.getHasAssignment()).isFalse();
        assertThat(item.getAssignmentId()).isNull();
        assertThat(item.getEffectiveDeadlineAt()).isNull();
    }

    @Test
    void liveSessionsTellWhetherTheCallerAttendedAndOtherActivitiesLeaveItNull() {
        CourseWeekActivity attended = activity(1L, CourseActivityType.LIVE_SESSION, null);
        CourseWeekActivity missed = activity(2L, CourseActivityType.LIVE_SESSION, null);
        CourseWeekActivity self = activity(3L, CourseActivityType.VOCABULARY, null);
        when(courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List.of(45L)))
                .thenReturn(List.of(attended, missed, self));
        when(courseLiveAttendanceRepository.findByStudentIdAndActivityIdIn(org.mockito.ArgumentMatchers.eq(10L), anyCollection()))
                .thenReturn(List.of(
                        com.example.english_app.entity.classroom.CourseLiveAttendance.builder().activity(attended).student(null)
                                .status(com.example.english_app.entity.enums.LiveAttendanceStatus.LATE).build(),
                        com.example.english_app.entity.classroom.CourseLiveAttendance.builder().activity(missed).student(null)
                                .status(com.example.english_app.entity.enums.LiveAttendanceStatus.ABSENT).build()));

        List<CourseWeekActivityResponse> items = service.getPublishedWeekDetailsForStudent(15L, 10L).getFirst().getActivities();

        assertThat(items.get(0).getUserAttended()).isTrue();
        assertThat(items.get(1).getUserAttended()).isFalse();
        assertThat(items.get(2).getUserAttended()).isNull();
    }

    @Test
    void courseWithOnlyDraftWeeksReturnsEmptyList() {
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(15L)).thenReturn(List.of(draft));

        assertThat(service.getPublishedWeekDetailsForStudent(15L, 10L)).isEmpty();
    }

    @Test
    void resolvesEffectiveDeadlineWithApprovedExtensionAndHidesNotYetOpenAssignments() {
        Assignment plain = Assignment.builder().id(100L).deadlineAt(now.plusDays(3)).build();
        Assignment extended = Assignment.builder().id(101L).deadlineAt(now.plusDays(3)).build();
        Assignment requestedOnly = Assignment.builder().id(102L).deadlineAt(now.plusDays(3)).build();
        Assignment notOpen = Assignment.builder().id(103L).deadlineAt(now.plusDays(9)).availableFrom(now.plusDays(2)).build();
        when(courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List.of(45L)))
                .thenReturn(List.of(
                        activity(1L, CourseActivityType.VOCABULARY, plain),
                        activity(2L, CourseActivityType.VOCABULARY, extended),
                        activity(3L, CourseActivityType.VOCABULARY, requestedOnly),
                        activity(4L, CourseActivityType.VOCABULARY, notOpen),
                        activity(5L, CourseActivityType.GRAMMAR, null)));
        when(assignmentRepository.findAllById(anyCollection())).thenReturn(List.of(plain, extended, requestedOnly, notOpen));
        when(assignmentExtensionRepository.findByStudentIdAndAssignmentIdIn(org.mockito.ArgumentMatchers.eq(10L), anyCollection()))
                .thenReturn(List.of(
                        AssignmentExtension.builder().assignment(extended).status(AssignmentExtensionStatus.APPROVED)
                                .requestedDeadline(now.plusDays(6)).build(),
                        AssignmentExtension.builder().assignment(requestedOnly).status(AssignmentExtensionStatus.REQUESTED)
                                .requestedDeadline(now.plusDays(7)).build()));

        List<CourseWeekActivityResponse> items = service.getPublishedWeekDetailsForStudent(15L, 10L).getFirst().getActivities();

        assertThat(items.get(0).getEffectiveDeadlineAt()).isEqualTo(plain.getDeadlineAt());
        assertThat(items.get(0).getAssignmentId()).isEqualTo(100L);
        assertThat(items.get(1).getEffectiveDeadlineAt()).isEqualTo(now.plusDays(6)); // approved extension wins
        assertThat(items.get(2).getEffectiveDeadlineAt()).isEqualTo(requestedOnly.getDeadlineAt()); // only requested: no effect
        assertThat(items.get(3).getHasAssignment()).isTrue();
        assertThat(items.get(3).getAssignmentId()).isNull(); // not open: hidden like in the assignment APIs
        assertThat(items.get(3).getEffectiveDeadlineAt()).isNull();
        assertThat(items.get(4).getHasAssignment()).isFalse();
    }

    @Test
    void requiresViewerAccess() {
        doThrow(ErrorCode.STUDENT_NOT_IN_COURSE.toException()).when(courseAccessService).requireAlumniViewer(10L, course);

        assertThatThrownBy(() -> service.getPublishedWeekDetailsForStudent(15L, 10L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.STUDENT_NOT_IN_COURSE));
    }
}
