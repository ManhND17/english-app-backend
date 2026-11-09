package com.example.english_app.service.classroom;

import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.dto.request.classroom.CourseStudentRequest;
import com.example.english_app.dto.request.classroom.UpdateCourseStudentStatusRequest;
import com.example.english_app.dto.response.classroom.CourseResponse;
import com.example.english_app.dto.response.classroom.CourseStudentResponse;
import com.example.english_app.dto.response.classroom.CourseStudentSummaryResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.dto.response.classroom.CourseStudentDetailResponse;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.mockito.Mockito;

@ExtendWith(MockitoExtension.class)
class CourseStudentServiceTest {
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private UserRepository userRepository;
    @Mock private StudentStatRepository studentStatRepository;
    @Mock private StudentDailyActivityRepository studentDailyActivityRepository;
    @Mock private ClassroomMapper classroomMapper;
    @Mock private CourseAccessService courseAccessService;
    @Mock private PlanAccessService planAccessService;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository submissionRepository;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private EnrollmentEligibilityService enrollmentEligibilityService;
    @Mock private EnrollmentLifecycleService enrollmentLifecycleService;
    @org.mockito.Spy private ClassroomProperties classroomProperties = new ClassroomProperties();
    @InjectMocks private CourseStudentService service;

    @Test
    void studentDetailCarriesTotalStudyMinutesFromDailyActivity() {
        Course course = Course.builder().id(10L).build();
        User student = User.builder().id(7L).fullName("An").email("an@test.vn").build();
        CourseStudent enrollment = CourseStudent.builder().id(5L).course(course).student(student)
                .status(ClassStudentStatus.ACTIVE).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(studentStatRepository.findByStudentIdIn(List.of(7L))).thenReturn(List.of(
                StudentStat.builder().studentId(7L).totalXp(500).build()
        ));
        StudentDailyActivityRepository.StudentStudyMinutesProjection projection = mock(StudentDailyActivityRepository.StudentStudyMinutesProjection.class);
        when(projection.getStudentId()).thenReturn(7L);
        when(projection.getTotalStudyMinutes()).thenReturn(120L);
        when(studentDailyActivityRepository.sumTotalStudyMinutesByStudentIdIn(List.of(7L))).thenReturn(List.of(projection));
        when(classroomMapper.toCourseStudentDetailResponse(eq(enrollment), any(), any())).thenAnswer(invocation ->
                CourseStudentDetailResponse.builder()
                        .id(5L)
                        .studentInfo(invocation.getArgument(1))
                        .studentProgress(invocation.getArgument(2))
                        .build());

        CourseStudentDetailResponse detail = service.getStudentInCourse(1L, 10L, 7L);

        assertNotNull(detail.getStudentProgress());
        assertEquals(120, detail.getStudentProgress().getTotalStudyMinutes());
    }

    @Test
    void studentDetailCarriesDefaultStatsWhenStatIsAbsentButStudyMinutesExist() {
        Course course = Course.builder().id(10L).build();
        User student = User.builder().id(7L).fullName("An").email("an@test.vn").build();
        CourseStudent enrollment = CourseStudent.builder().id(5L).course(course).student(student)
                .status(ClassStudentStatus.ACTIVE).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(studentStatRepository.findByStudentIdIn(List.of(7L))).thenReturn(List.of());
        StudentDailyActivityRepository.StudentStudyMinutesProjection projection = mock(StudentDailyActivityRepository.StudentStudyMinutesProjection.class);
        when(projection.getStudentId()).thenReturn(7L);
        when(projection.getTotalStudyMinutes()).thenReturn(75L);
        when(studentDailyActivityRepository.sumTotalStudyMinutesByStudentIdIn(List.of(7L))).thenReturn(List.of(projection));
        when(classroomMapper.toCourseStudentDetailResponse(eq(enrollment), any(), any())).thenAnswer(invocation ->
                CourseStudentDetailResponse.builder()
                        .id(5L)
                        .studentInfo(invocation.getArgument(1))
                        .studentProgress(invocation.getArgument(2))
                        .build());

        CourseStudentDetailResponse detail = service.getStudentInCourse(1L, 10L, 7L);

        assertNotNull(detail.getStudentProgress());
        assertEquals(75, detail.getStudentProgress().getTotalStudyMinutes());
        assertEquals(0, detail.getStudentProgress().getTotalXp());
        assertEquals((short) 0, detail.getStudentProgress().getCurrentStreak());
    }

    @Test
    void studentDetailCarriesProfileAndAssignmentResultsOfTheCourse() {
        Course course = Course.builder().id(10L).build();
        User student = User.builder().id(7L).fullName("An").email("an@test.vn").phone("0901").build();
        CourseStudent enrollment = CourseStudent.builder().id(5L).course(course).student(student)
                .status(ClassStudentStatus.INACTIVE).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(studentStatRepository.findByStudentIdIn(List.of(7L))).thenReturn(List.of());
        when(assignmentRepository.countByCourseId(10L)).thenReturn(4L);
        when(submissionRepository.summarizeStudentsInCourse(10L, List.of(7L))).thenReturn(List.of(
                new AssignmentSubmissionRepository.StudentAssignmentSummary(7L, 3L, 82.456)));
        when(classroomMapper.toCourseStudentDetailResponse(eq(enrollment), any(), any())).thenAnswer(invocation ->
                CourseStudentDetailResponse.builder().id(5L).studentInfo(invocation.getArgument(1)).build());

        CourseStudentDetailResponse detail = service.getStudentInCourse(1L, 10L, 7L);

        verify(courseAccessService).requireTeacherOrAdmin(1L, course);
        assertEquals("0901", detail.getStudentInfo().getPhone());
        assertEquals(3L, detail.getCompletedAssignments());
        assertEquals(4L, detail.getTotalAssignments());
        assertEquals(82.5, detail.getAverageScore());
    }

    @Test
    void studentWithoutSubmissionsHasNoAverage() {
        Course course = Course.builder().id(10L).build();
        CourseStudent enrollment = CourseStudent.builder().id(5L).course(course)
                .student(User.builder().id(7L).build()).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(assignmentRepository.countByCourseId(10L)).thenReturn(2L);
        when(submissionRepository.summarizeStudentsInCourse(10L, List.of(7L))).thenReturn(List.of());
        when(classroomMapper.toCourseStudentDetailResponse(eq(enrollment), any(), any()))
                .thenReturn(CourseStudentDetailResponse.builder().id(5L).build());

        CourseStudentDetailResponse detail = service.getStudentInCourse(1L, 10L, 7L);

        assertEquals(0L, detail.getCompletedAssignments());
        assertEquals(2L, detail.getTotalAssignments());
        assertNull(detail.getAverageScore());
    }

    @Test
    void summaryCountsTheWholeCourseAndAveragesTheStudentsAverages() {
        when(courseRepository.findById(10L)).thenReturn(Optional.of(Course.builder().id(10L).build()));
        when(courseStudentRepository.countByCourseIdAndStatus(10L, ClassStudentStatus.ACTIVE)).thenReturn(3L);
        when(courseStudentRepository.countByCourseIdAndStatus(10L, ClassStudentStatus.INACTIVE)).thenReturn(1L);
        when(submissionRepository.averageScoresOfStudentsInCourse(10L)).thenReturn(List.of(9.5, 7.0));

        CourseStudentSummaryResponse summary = service.summary(1L, 10L);

        assertEquals(4, summary.getTotal());
        assertEquals(3, summary.getActive());
        assertEquals(1, summary.getInactive());
        assertEquals(8.3, summary.getAverageScore());
        assertEquals(2, summary.getGradedStudents());
    }

    @Test
    void summaryWithoutGradedWorkHasNoAverage() {
        when(courseRepository.findById(10L)).thenReturn(Optional.of(Course.builder().id(10L).build()));
        when(submissionRepository.averageScoresOfStudentsInCourse(10L)).thenReturn(List.of());

        assertNull(service.summary(1L, 10L).getAverageScore());
    }

    @Test
    void studentOutsideTheCourseIsNotFound() {
        Course course = Course.builder().id(10L).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.getStudentInCourse(1L, 10L, 7L));

        assertEquals(ErrorCode.STUDENT_NOT_IN_COURSE, error.getErrorCode());
    }

    @Test
    void updateStatusSuspendsEnrollment() {
        Course course = Course.builder().id(10L).build();
        CourseStudent enrollment = CourseStudent.builder().id(5L).course(course).status(ClassStudentStatus.ACTIVE).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(courseStudentRepository.save(any(CourseStudent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(classroomMapper.toCourseStudentResponse(any())).thenReturn(CourseStudentResponse.builder().build());

        service.updateStudentStatus(1L, 10L, 7L, UpdateCourseStudentStatusRequest.builder()
                .status(ClassStudentStatus.INACTIVE).build());

        verify(courseAccessService).requireAdmin(1L);
        assertEquals(ClassStudentStatus.INACTIVE, enrollment.getStatus());
    }

    @Test
    void blankCandidateKeywordListsPaidStudentsNotYetEnrolled() {
        // Basic accounts cannot join any class: a Premium class lists Premium and Pro Max learners only.
        Course course = Course.builder().id(10L).requiredPlan(PlanName.PREMIUM).build();
        Pageable pageable = PageRequest.of(0, 20);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(userRepository.searchEnrollmentCandidates(eq(null), eq(Role.STUDENT), eq(false),
                eq(List.of(PlanName.PREMIUM, PlanName.PRO_MAX)), any(LocalDateTime.class), eq(10L), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(User.builder().id(7L).fullName("An").email("an@test.vn").build()), pageable, 1));

        PageResponse<UserResponse> result = service.findStudentCandidates(1L, 10L, "   ", pageable);

        verify(courseAccessService).requireAdmin(1L);
        assertEquals(1, result.getContent().size());
        assertEquals(7L, result.getContent().get(0).getId());
    }

    @Test
    void updateStatusRejectsStudentOutsideCourse() {
        Course course = Course.builder().id(10L).build();
        when(courseRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.updateStudentStatus(1L, 10L, 7L,
                UpdateCourseStudentStatusRequest.builder().status(ClassStudentStatus.ACTIVE).build()));

        assertEquals(ErrorCode.STUDENT_NOT_IN_COURSE, error.getErrorCode());
        verify(courseStudentRepository, never()).save(any());
    }

    @Test
    void studentBelowTheCoursePlanIsRejected() {
        Course course = Course.builder().id(10L).isActive(true).requiredPlan(PlanName.PRO_MAX).build();
        when(courseRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(course));
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.STUDENT).build()));
        when(planAccessService.canAttend(7L, PlanName.PRO_MAX)).thenReturn(false);

        AppException error = assertThrows(AppException.class, () -> service.addStudentToCourse(2L, 10L, enroll(7L)));

        assertEquals(ErrorCode.STUDENT_PLAN_TOO_LOW, error.getErrorCode());
        verify(courseStudentRepository, never()).save(any());
    }

    @Test
    void higherPlanJoinsALowerCourse() {
        Course course = Course.builder().id(10L).isActive(true).requiredPlan(PlanName.PREMIUM).build();
        when(courseRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(course));
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.STUDENT).build()));
        when(planAccessService.canAttend(7L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.save(any(CourseStudent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.addStudentToCourse(2L, 10L, enroll(7L));

        verify(courseStudentRepository).save(argThat(cs -> cs.getStatus() == ClassStudentStatus.ACTIVE));
    }

    @Test
    void addStudentReactivatesInactiveRecordAndWaitlistsPendingWhenCourseFillsLastSeat() {
        User teacher = User.builder().id(3L).fullName("Co Giao").build();
        Course course = Course.builder().id(10L).name("IELTS B1").teacher(teacher)
                .isActive(true).requiredPlan(PlanName.PREMIUM).maxStudents((short) 2).build();
        User student = User.builder().id(7L).fullName("An").role(Role.STUDENT).build();
        CourseStudent existing = CourseStudent.builder().id(55L).course(course).student(student)
                .status(ClassStudentStatus.INACTIVE).build();
        when(courseRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(existing));
        when(userRepository.findById(7L)).thenReturn(Optional.of(student));
        when(planAccessService.canAttend(7L, PlanName.PREMIUM)).thenReturn(true);
        when(courseStudentRepository.save(any(CourseStudent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(courseStudentRepository.countByCourseIdAndStatus(10L, ClassStudentStatus.ACTIVE)).thenReturn(2L);

        service.addStudentToCourse(2L, 10L, enroll(7L));

        assertEquals(ClassStudentStatus.ACTIVE, existing.getStatus());
        verify(enrollmentLifecycleService).completePendingOnDirectAdd(10L, 7L, 2L);
        verify(enrollmentLifecycleService).notifyTeacherStudentJoined(eq(course), eq(student), any());
        verify(enrollmentLifecycleService).waitlistPendingForCourse(
                course, 2L, EnrollmentLifecycleService.REASON_COURSE_FULL);
    }

    @Test
    void reactivatingStudentBelowTheCoursePlanIsRejected() {
        Course course = Course.builder().id(10L).requiredPlan(PlanName.PRO_MAX).build();
        CourseStudent enrollment = CourseStudent.builder().id(5L).course(course).status(ClassStudentStatus.INACTIVE).build();
        when(courseRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(course));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(planAccessService.canAttend(7L, PlanName.PRO_MAX)).thenReturn(false);

        AppException error = assertThrows(AppException.class, () -> service.updateStudentStatus(1L, 10L, 7L,
                UpdateCourseStudentStatusRequest.builder().status(ClassStudentStatus.ACTIVE).build()));

        assertEquals(ErrorCode.STUDENT_PLAN_TOO_LOW, error.getErrorCode());
        assertEquals(ClassStudentStatus.INACTIVE, enrollment.getStatus());
    }

    @Test
    void candidatesOfAPremiumCourseAreLimitedToPremiumAndHigher() {
        Course course = Course.builder().id(10L).requiredPlan(PlanName.PREMIUM).build();
        Pageable pageable = PageRequest.of(0, 20);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(userRepository.searchEnrollmentCandidates(eq(null), eq(Role.STUDENT), eq(false),
                eq(List.of(PlanName.PREMIUM, PlanName.PRO_MAX)), any(LocalDateTime.class), eq(10L), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        assertEquals(0, service.findStudentCandidates(1L, 10L, null, pageable).getContent().size());
    }

    private static CourseStudentRequest enroll(Long studentId) {
        CourseStudentRequest request = new CourseStudentRequest();
        request.setStudentId(studentId);
        return request;
    }

    @Test
    void aStudentSeesACourseTheyAreActiveIn() {
        Course course = Course.builder().id(5L).name("IELTS 5.0").isActive(true).build();
        CourseResponse response = CourseResponse.builder().id(5L).name("IELTS 5.0").build();
        when(courseRepository.findById(5L)).thenReturn(Optional.of(course));
        when(classroomMapper.toCourseResponse(course)).thenReturn(response);

        assertSame(response, service.getCourseForStudent(7L, 5L));
        verify(courseAccessService).requireActiveStudent(7L, course);
    }

    @Test
    void aCourseTheStudentIsNotInIsRefused() {
        Course course = Course.builder().id(5L).isActive(true).build();
        when(courseRepository.findById(5L)).thenReturn(Optional.of(course));
        Mockito.doThrow(ErrorCode.STUDENT_NOT_IN_COURSE.toException())
                .when(courseAccessService).requireActiveStudent(7L, course);

        assertThrows(AppException.class, () -> service.getCourseForStudent(7L, 5L));
        verify(classroomMapper, Mockito.never()).toCourseResponse(any());
    }

    @Test
    void anUnknownCourseIsNotFound() {
        when(courseRepository.findById(5L)).thenReturn(Optional.empty());

        AppException error = assertThrows(AppException.class, () -> service.getCourseForStudent(7L, 5L));
        assertEquals(ErrorCode.COURSE_NOT_FOUND, error.getErrorCode());
    }
}
