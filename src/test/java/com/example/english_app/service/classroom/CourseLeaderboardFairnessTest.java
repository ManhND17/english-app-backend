package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseLeaderboardResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseLeaderboardMetric;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseLeaderboardFairnessTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository assignmentSubmissionRepository;
    @Mock private StudentDailyActivityRepository studentDailyActivityRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private UserRepository userRepository;

    @InjectMocks private CourseLeaderboardService service;

    private Course course;
    private User student;

    @BeforeEach
    void setUp() {
        course = Course.builder().id(100L).name("IELTS").startDate(LocalDate.of(2026, 11, 1))
                .endDate(LocalDate.of(2026, 12, 31)).build();
        student = User.builder().id(1L).fullName("Nguyen Van An").email("an@gmail.com").role(Role.STUDENT).build();
        lenient().when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        lenient().when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE))
                .thenReturn(List.of(CourseStudent.builder().course(course).student(student)
                        .status(ClassStudentStatus.ACTIVE).build()));
    }

    private AssignmentSubmission submission(Assignment assignment, AssignmentSubmissionStatus status, Double score) {
        return AssignmentSubmission.builder().assignment(assignment).student(student).status(status)
                .score(score == null ? null : BigDecimal.valueOf(score))
                .submittedAt(LocalDateTime.of(2026, 11, 3, 10, 0)).build();
    }

    @Test
    void aSubmissionNotGradedYetCountsAsSubmittedButNotAsAZeroInTheAverage() {
        Assignment graded = Assignment.builder().id(101L).course(course).title("1").build();
        Assignment waiting = Assignment.builder().id(102L).course(course).title("2").build();
        CourseWeek week = CourseWeek.builder().id(10L).course(course).weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 2)).status(CourseWeekStatus.PUBLISHED).build();
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(week));
        when(courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List.of(10L))).thenReturn(List.of(
                CourseWeekActivity.builder().id(1L).week(week).assignment(graded).build(),
                CourseWeekActivity.builder().id(2L).week(week).assignment(waiting).build()));
        when(assignmentRepository.findAllByCourseId(100L)).thenReturn(List.of(graded, waiting));
        when(assignmentSubmissionRepository.findByAssignmentIdIn(Set.of(101L, 102L))).thenReturn(List.of(
                submission(graded, AssignmentSubmissionStatus.GRADED, 90.0),
                submission(waiting, AssignmentSubmissionStatus.SUBMITTED, null)));

        CourseLeaderboardResponse response = service.getLeaderboard(100L, CourseLeaderboardMetric.COURSE_POINTS,
                CourseLeaderboardPeriod.COURSE, null, 1L);

        var entry = response.getRankings().getFirst();
        assertThat(entry.getSubmittedCount()).isEqualTo(2);
        assertThat(entry.getAverageScore()).isEqualTo(90.0);
        assertThat(entry.getCompletionRate()).isEqualTo(100.0);
    }

    @Test
    void inAWeekRankingALateJoinerIsHeldOnlyToWhatOpenedAfterJoining() {
        // Joined Wednesday 11 Nov: the Monday assignment of that week is revision, only Thursday's is required.
        CourseStudent joined = CourseStudent.builder().course(course).student(student)
                .status(ClassStudentStatus.ACTIVE).joinedAt(LocalDateTime.of(2026, 11, 11, 9, 0)).build();
        when(courseStudentRepository.findByCourseIdAndStatus(100L, ClassStudentStatus.ACTIVE)).thenReturn(List.of(joined));
        Assignment monday = Assignment.builder().id(101L).course(course).title("Mon")
                .availableFrom(LocalDateTime.of(2026, 11, 9, 0, 0)).build();
        Assignment thursday = Assignment.builder().id(102L).course(course).title("Thu")
                .availableFrom(LocalDateTime.of(2026, 11, 12, 0, 0)).build();
        CourseWeek week = CourseWeek.builder().id(10L).course(course).weekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 9)).status(CourseWeekStatus.PUBLISHED).build();
        when(courseWeekRepository.findById(10L)).thenReturn(Optional.of(week));
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(10L)).thenReturn(List.of(
                CourseWeekActivity.builder().id(1L).week(week).assignment(monday).build(),
                CourseWeekActivity.builder().id(2L).week(week).assignment(thursday).build()));
        when(assignmentRepository.findAllByCourseId(100L)).thenReturn(List.of(monday, thursday));
        when(assignmentSubmissionRepository.findByAssignmentIdIn(Set.of(101L, 102L))).thenReturn(List.of(
                submission(thursday, AssignmentSubmissionStatus.GRADED, 80.0)));
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));

        var entry = service.getLeaderboard(100L, CourseLeaderboardMetric.COURSE_POINTS,
                CourseLeaderboardPeriod.WEEK, 10L, 1L).getRankings().getFirst();

        assertThat(entry.getTotalAssignments()).isEqualTo(1);
        assertThat(entry.getCompletionRate()).isEqualTo(100.0);
    }

    @Test
    void aLearnerCannotRankADraftWeekButStaffCan() {
        CourseWeek draft = CourseWeek.builder().id(11L).course(course).weekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 9)).status(CourseWeekStatus.DRAFT).build();
        lenient().when(courseWeekRepository.findById(11L)).thenReturn(Optional.of(draft));
        lenient().when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(draft));
        lenient().when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(11L)).thenReturn(List.of());
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));

        CourseLeaderboardResponse asLearner = service.getLeaderboard(100L, CourseLeaderboardMetric.COURSE_POINTS,
                CourseLeaderboardPeriod.WEEK, 11L, 1L);

        assertThat(asLearner.getWeekId()).isNull();

        User admin = User.builder().id(9L).role(Role.ADMIN).build();
        when(userRepository.findById(9L)).thenReturn(Optional.of(admin));

        CourseLeaderboardResponse asAdmin = service.getLeaderboard(100L, CourseLeaderboardMetric.COURSE_POINTS,
                CourseLeaderboardPeriod.WEEK, 11L, 9L);

        assertThat(asAdmin.getWeekId()).isEqualTo(11L);
    }
}
