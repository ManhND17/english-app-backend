package com.example.english_app.service.course;

import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.dto.request.course.ApplyLiveScheduleRequest;
import com.example.english_app.dto.request.course.UpdateLiveAttendanceRequest;
import com.example.english_app.dto.response.course.*;
import com.example.english_app.entity.course.*;
import com.example.english_app.entity.enums.*;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.course.*;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseLiveScheduleServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private CourseLiveAttendanceRepository courseLiveAttendanceRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private CourseWeekService courseWeekService;
    @Mock private CourseActivityService courseActivityService;
    @Mock private StudentDailyActivityRepository studentDailyActivityRepository;
    @Mock private LiveSessionConflictGuard liveSessionConflictGuard;
    @Mock private TeacherAgendaService teacherAgendaService;

    @InjectMocks private CourseLiveScheduleService liveScheduleService;

    private User teacher;
    private User student;
    private Course course;
    private CourseWeek week1;
    private CourseWeek week2;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(1L).fullName("Teacher One").role(Role.TEACHER).build();
        student = User.builder().id(10L).fullName("Student Ten").email("student@test.com").role(Role.STUDENT).build();
        course = Course.builder()
                .id(100L)
                .name("Pro Max IELTS")
                .teacher(teacher)
                .status(CourseStatus.IN_PROGRESS)
                .requiredPlan(PlanName.PRO_MAX)
                .build();
        week1 = CourseWeek.builder()
                .id(201L)
                .course(course)
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9))
                .status(CourseWeekStatus.PUBLISHED)
                .build();
        week2 = CourseWeek.builder()
                .id(202L)
                .course(course)
                .weekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 16))
                .status(CourseWeekStatus.PUBLISHED)
                .build();
    }

    @Test
    @DisplayName("Apply recurring schedule creates sessions when no conflicts exist")
    void testApplyRecurringScheduleSuccess() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseAccessService.requireWeekPlanner(1L, course)).thenReturn(teacher);
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(week1, week2));

        when(courseActivityService.calculateExactStartsAt(eq(week1), eq((short) 2), any()))
                .thenReturn(LocalDateTime.of(2026, 11, 10, 19, 30));
        when(courseActivityService.calculateExactEndsAt(any(), eq((short) 90)))
                .thenReturn(LocalDateTime.of(2026, 11, 10, 21, 0));
        when(courseActivityService.calculateExactStartsAt(eq(week2), eq((short) 2), any()))
                .thenReturn(LocalDateTime.of(2026, 11, 17, 19, 30));

        when(courseWeekActivityRepository.findConflictingLiveSessionsInCourse(eq(100L), any(), any(), eq(null)))
                .thenReturn(List.of());
        when(courseWeekActivityRepository.findConflictingLiveSessionsForTeacher(eq(1L), eq(100L), any(), any(), eq(null)))
                .thenReturn(List.of());

        when(courseWeekActivityRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(courseWeekService.mapActivityToResponse(any())).thenReturn(CourseWeekActivityResponse.builder().id(501L).build());

        ApplyLiveScheduleRequest request = ApplyLiveScheduleRequest.builder()
                .dayOfWeek((short) 2)
                .liveStartsAt(LocalTime.of(19, 30))
                .liveDurationMinutes((short) 90)
                .liveMeetingUrl("https://meet.google.com/abc-def-ghi")
                .title("Luyện phát âm chuyên sâu")
                .build();

        ApplyLiveScheduleResponse response = liveScheduleService.applyRecurringSchedule(100L, request, 1L);

        assertEquals(2, response.getAppliedCount());
        assertEquals(0, response.getSkippedCount());
        verify(courseWeekActivityRepository, times(2)).save(any());
    }

    @Test
    @DisplayName("Join live session records attendance and accumulates study time")
    void testJoinLiveSessionSuccess() {
        LocalDateTime startsAt = LocalDateTime.now().plusMinutes(5); // 5 mins in future: window is open
        LocalDateTime endsAt = startsAt.plusMinutes(90);

        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(301L)
                .week(week1)
                .activityType(CourseActivityType.LIVE_SESSION)
                .title("Speaking Masterclass")
                .liveMeetingUrl("https://meet.google.com/test")
                .exactStartsAt(startsAt)
                .exactEndsAt(endsAt)
                .liveDurationMinutes((short) 90)
                .build();

        CourseStudent courseStudent = CourseStudent.builder()
                .course(course)
                .student(student)
                .status(CourseStudentStatus.ACTIVE)
                .build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(100L, 10L)).thenReturn(Optional.of(courseStudent));
        when(courseWeekActivityRepository.findByIdForUpdate(301L)).thenReturn(Optional.of(activity));
        when(courseLiveAttendanceRepository.findByActivityIdAndStudentId(301L, 10L)).thenReturn(Optional.empty());

        when(courseLiveAttendanceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LiveSessionJoinResponse response = liveScheduleService.joinLiveSession(100L, 301L, 10L);

        assertNotNull(response);
        assertEquals("https://meet.google.com/test", response.getMeetingUrl());
        assertEquals(LiveAttendanceStatus.ON_TIME, response.getAttendanceStatus());
        assertEquals(90, response.getStudyMinutes());

        verify(courseLiveAttendanceRepository).save(any(CourseLiveAttendance.class));
        verify(studentDailyActivityRepository).accumulate(eq(10L), eq(startsAt.toLocalDate()), eq(90 * 60), eq(0), any());
    }

    @Test
    @DisplayName("Joining again returns the first attendance without adding study minutes or a second row")
    void testJoinLiveSessionIsIdempotent() {
        LocalDateTime startsAt = LocalDateTime.now().minusMinutes(40);
        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(305L)
                .week(week1)
                .activityType(CourseActivityType.LIVE_SESSION)
                .liveMeetingUrl("https://meet.google.com/test")
                .exactStartsAt(startsAt)
                .exactEndsAt(startsAt.plusMinutes(90))
                .liveDurationMinutes((short) 90)
                .build();
        CourseStudent courseStudent = CourseStudent.builder()
                .course(course).student(student).status(CourseStudentStatus.ACTIVE).build();
        LocalDateTime firstJoin = startsAt.plusMinutes(20);
        CourseLiveAttendance first = CourseLiveAttendance.builder()
                .activity(activity).student(student).joinedAt(firstJoin)
                .status(LiveAttendanceStatus.LATE).studyMinutes(90).build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(100L, 10L)).thenReturn(Optional.of(courseStudent));
        when(courseWeekActivityRepository.findByIdForUpdate(305L)).thenReturn(Optional.of(activity));
        when(courseLiveAttendanceRepository.findByActivityIdAndStudentId(305L, 10L)).thenReturn(Optional.of(first));

        LiveSessionJoinResponse response = liveScheduleService.joinLiveSession(100L, 305L, 10L);

        assertEquals(LiveAttendanceStatus.LATE, response.getAttendanceStatus());
        assertEquals(firstJoin, response.getJoinedAt());
        assertEquals(90, response.getStudyMinutes());
        verify(courseLiveAttendanceRepository, never()).save(any());
        verifyNoInteractions(studentDailyActivityRepository);
    }

    private CourseWeekActivity liveActivity(Long id, CourseWeek week) {
        LocalDateTime startsAt = LocalDateTime.now().plusMinutes(5);
        return CourseWeekActivity.builder().id(id).week(week).activityType(CourseActivityType.LIVE_SESSION)
                .liveMeetingUrl("https://meet.google.com/secret").exactStartsAt(startsAt)
                .exactEndsAt(startsAt.plusMinutes(60)).liveDurationMinutes((short) 60).build();
    }

    private void enrolledStudent() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(100L, 10L)).thenReturn(Optional.of(
                CourseStudent.builder().course(course).student(student).status(CourseStudentStatus.ACTIVE).build()));
    }

    private void assertJoinRejected(Long activityId, ErrorCode expected) {
        AppException ex = assertThrows(AppException.class, () -> liveScheduleService.joinLiveSession(100L, activityId, 10L));
        assertEquals(expected, ex.getErrorCode());
        verifyNoInteractions(courseLiveAttendanceRepository, studentDailyActivityRepository);
    }

    @Test
    @DisplayName("Join never hands out the link for a DRAFT week, a cancelled session or another course's session")
    void testJoinRejectsDraftCancelledAndForeignSessions() {
        enrolledStudent();
        week1.setStatus(CourseWeekStatus.DRAFT);
        when(courseWeekActivityRepository.findByIdForUpdate(401L)).thenReturn(Optional.of(liveActivity(401L, week1)));
        assertJoinRejected(401L, ErrorCode.LIVE_SESSION_NOT_FOUND);

        week1.setStatus(CourseWeekStatus.PUBLISHED);
        CourseWeekActivity cancelled = liveActivity(402L, week1);
        cancelled.setLiveStatus(CourseLiveStatus.CANCELLED);
        when(courseWeekActivityRepository.findByIdForUpdate(402L)).thenReturn(Optional.of(cancelled));
        assertJoinRejected(402L, ErrorCode.LIVE_SESSION_NOT_FOUND);

        Course other = Course.builder().id(999L).build();
        CourseWeek foreign = CourseWeek.builder().id(300L).course(other).status(CourseWeekStatus.PUBLISHED).build();
        when(courseWeekActivityRepository.findByIdForUpdate(403L)).thenReturn(Optional.of(liveActivity(403L, foreign)));
        assertJoinRejected(403L, ErrorCode.LIVE_SESSION_NOT_FOUND);

        CourseWeekActivity notLive = liveActivity(404L, week1);
        notLive.setActivityType(CourseActivityType.VOCABULARY);
        when(courseWeekActivityRepository.findByIdForUpdate(404L)).thenReturn(Optional.of(notLive));
        assertJoinRejected(404L, ErrorCode.LIVE_SESSION_NOT_FOUND);
    }

    @Test
    @DisplayName("Join is refused to a non-member, outside a Pro Max or ended course, and when the plan lapsed")
    void testJoinRejectsNonMemberWrongCourseAndLapsedPlan() {
        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(100L, 10L)).thenReturn(Optional.empty());
        assertJoinRejected(401L, ErrorCode.COURSE_ACCESS_DENIED);

        enrolledStudent();
        org.mockito.Mockito.doThrow(ErrorCode.STUDENT_PLAN_TOO_LOW.toException())
                .when(courseAccessService).requireActiveStudent(10L, course);
        assertJoinRejected(401L, ErrorCode.STUDENT_PLAN_TOO_LOW);
        verify(courseWeekActivityRepository, never()).findByIdForUpdate(any());

        course.setRequiredPlan(PlanName.PREMIUM);
        assertJoinRejected(401L, ErrorCode.LIVE_SESSION_NOT_ALLOWED);

        course.setRequiredPlan(PlanName.PRO_MAX);
        course.setStatus(CourseStatus.ENDED);
        assertJoinRejected(401L, ErrorCode.COURSE_CLOSED);
    }

    @Test
    @DisplayName("Join live session throws LIVE_SESSION_NOT_STARTED if earlier than 15 mins")
    void testJoinLiveSessionNotStarted() {
        LocalDateTime startsAt = LocalDateTime.now().plusMinutes(30); // 30 mins ahead
        LocalDateTime endsAt = startsAt.plusMinutes(60);

        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(302L)
                .week(week1)
                .activityType(CourseActivityType.LIVE_SESSION)
                .exactStartsAt(startsAt)
                .exactEndsAt(endsAt)
                .build();

        CourseStudent courseStudent = CourseStudent.builder()
                .course(course)
                .student(student)
                .status(CourseStudentStatus.ACTIVE)
                .build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(100L, 10L)).thenReturn(Optional.of(courseStudent));
        when(courseWeekActivityRepository.findByIdForUpdate(302L)).thenReturn(Optional.of(activity));

        AppException ex = assertThrows(AppException.class, () ->
                liveScheduleService.joinLiveSession(100L, 302L, 10L));
        assertEquals(ErrorCode.LIVE_SESSION_NOT_STARTED.getCode(), ex.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Get live attendances summarizes on_time, late, and absent students")
    void testGetLiveAttendances() {
        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(303L)
                .week(week1)
                .activityType(CourseActivityType.LIVE_SESSION)
                .title("Grammar Clinic")
                .exactStartsAt(LocalDateTime.of(2026, 11, 10, 19, 30))
                .exactEndsAt(LocalDateTime.of(2026, 11, 10, 21, 0))
                .build();

        User student2 = User.builder().id(11L).fullName("Student Two").email("s2@test.com").build();
        CourseStudent cs1 = CourseStudent.builder().course(course).student(student).status(CourseStudentStatus.ACTIVE).build();
        CourseStudent cs2 = CourseStudent.builder().course(course).student(student2).status(CourseStudentStatus.ACTIVE).build();

        CourseLiveAttendance att1 = CourseLiveAttendance.builder()
                .activity(activity)
                .student(student)
                .status(LiveAttendanceStatus.ON_TIME)
                .joinedAt(LocalDateTime.of(2026, 11, 10, 19, 25))
                .studyMinutes(90)
                .build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseWeekActivityRepository.findById(303L)).thenReturn(Optional.of(activity));
        when(courseStudentRepository.findByCourseIdAndStatus(100L, CourseStudentStatus.ACTIVE)).thenReturn(List.of(cs1, cs2));
        when(courseLiveAttendanceRepository.findByActivityId(303L)).thenReturn(List.of(att1));

        LiveAttendanceResponse response = liveScheduleService.getLiveAttendances(100L, 303L, 1L);

        assertEquals(2, response.getTotalStudents());
        assertEquals(1, response.getAttendedCount());
        assertEquals(1, response.getAbsentCount());
        assertEquals(2, response.getStudents().size());
    }

    @Test
    @DisplayName("Teacher updates student live attendance status manually")
    void testUpdateLiveAttendance() {
        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(304L)
                .week(week1)
                .activityType(CourseActivityType.LIVE_SESSION)
                .build();

        when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
        when(courseWeekActivityRepository.findById(304L)).thenReturn(Optional.of(activity));
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(courseLiveAttendanceRepository.findByActivityIdAndStudentId(304L, 10L)).thenReturn(Optional.empty());
        when(courseLiveAttendanceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateLiveAttendanceRequest req = UpdateLiveAttendanceRequest.builder()
                .status(LiveAttendanceStatus.EXCUSED)
                .note("Bận thi học kỳ có phép")
                .build();

        StudentLiveAttendanceDto dto = liveScheduleService.updateLiveAttendance(100L, 304L, 10L, req, 1L);

        assertEquals(LiveAttendanceStatus.EXCUSED, dto.getStatus());
        assertEquals("Bận thi học kỳ có phép", dto.getNote());
    }

    @Test
    void plannerSeesTheCourseTeachersSessionsInAllTheirCourses() {
        Course other = Course.builder().id(11L).teacher(teacher).build();
        LocalDate monday = LocalDate.of(2026, 11, 30);
        WeekSchedule week = new WeekSchedule(monday, monday.plusDays(6), List.of());
        when(courseRepository.findById(course.getId())).thenReturn(Optional.of(course));
        when(courseRepository.findByTeacherIdOrderByIdAsc(teacher.getId())).thenReturn(List.of(course, other));
        when(teacherAgendaService.liveSchedule(List.of(course.getId(), 11L), monday)).thenReturn(week);

        assertSame(week, liveScheduleService.getTeacherWeek(course.getId(), monday, 99L));
        verify(courseAccessService).requireWeekPlanner(99L, course);
    }

    @Test
    void someoneWhoCannotPlanTheCourseCannotSeeTheTeachersWeek() {
        when(courseRepository.findById(course.getId())).thenReturn(Optional.of(course));
        when(courseAccessService.requireWeekPlanner(99L, course)).thenThrow(ErrorCode.COURSE_ACCESS_DENIED.toException());

        assertThrows(AppException.class, () -> liveScheduleService.getTeacherWeek(course.getId(), null, 99L));
        verifyNoInteractions(teacherAgendaService);
    }
}
