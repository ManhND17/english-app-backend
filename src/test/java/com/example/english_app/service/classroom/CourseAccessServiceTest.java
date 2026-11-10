package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseAccessServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private PlanAccessService planAccessService;
    @InjectMocks private CourseAccessService accessService;

    @Test
    void rejectsTeacherWhoDoesNotOwnCourse() {
        Course course = Course.builder().id(10L)
                .teacher(User.builder().id(1L).role(Role.TEACHER).build()).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).role(Role.TEACHER).build()));

        AppException error = assertThrows(AppException.class,
                () -> accessService.requireTeacherOrAdmin(2L, course));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void allowsAdminToManageAnyCourse() {
        Course course = Course.builder().id(10L)
                .teacher(User.builder().id(1L).role(Role.TEACHER).build()).build();
        User admin = User.builder().id(2L).role(Role.ADMIN).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));

        assertSame(admin, accessService.requireTeacherOrAdmin(2L, course));
    }

    @Test
    void runningACourseRejectsEvenItsOwnTeacher() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).role(Role.TEACHER).build()));

        AppException error = assertThrows(AppException.class, () -> accessService.requireAdmin(1L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void runningACourseAllowsAdmin() {
        User admin = User.builder().id(2L).role(Role.ADMIN).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));

        assertSame(admin, accessService.requireAdmin(2L));
    }

    @Test
    void teacherChangesOnlyWhatTheyAdded() {
        Course course = Course.builder().id(10L)
                .teacher(User.builder().id(1L).role(Role.TEACHER).build()).build();
        User teacher = User.builder().id(1L).role(Role.TEACHER).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(teacher));

        assertSame(teacher, accessService.requireOwnerOrAdmin(1L, course, 1L));
        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, assertThrows(AppException.class,
                () -> accessService.requireOwnerOrAdmin(1L, course, 9L)).getErrorCode());
        // Added before authors were recorded, i.e. by the admin.
        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, assertThrows(AppException.class,
                () -> accessService.requireOwnerOrAdmin(1L, course, null)).getErrorCode());
    }

    @Test
    void adminChangesAnything() {
        Course course = Course.builder().id(10L)
                .teacher(User.builder().id(1L).role(Role.TEACHER).build()).build();
        User admin = User.builder().id(2L).role(Role.ADMIN).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));

        assertSame(admin, accessService.requireOwnerOrAdmin(2L, course, 1L));
        assertSame(admin, accessService.requireOwnerOrAdmin(2L, course, null));
    }

    @Test
    void courseTeacherCheckRejectsAdmin() {
        Course course = Course.builder().id(10L)
                .teacher(User.builder().id(1L).role(Role.TEACHER).build()).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).role(Role.ADMIN).build()));

        AppException error = assertThrows(AppException.class,
                () -> accessService.requireCourseTeacher(2L, course));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void courseTeacherCheckRejectsTeacherOfAnotherCourse() {
        Course course = Course.builder().id(10L)
                .teacher(User.builder().id(1L).role(Role.TEACHER).build()).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).role(Role.TEACHER).build()));

        AppException error = assertThrows(AppException.class,
                () -> accessService.requireCourseTeacher(2L, course));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void courseTeacherCheckAllowsOwner() {
        User owner = User.builder().id(1L).role(Role.TEACHER).build();
        Course course = Course.builder().id(10L).teacher(owner).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));

        assertSame(owner, accessService.requireCourseTeacher(1L, course));
    }

    @Test
    void studentViewerAllowsTeacherWithTheStudentActiveInOneOfTheirCourses() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).role(Role.TEACHER).build()));
        when(courseStudentRepository.existsByStudentIdAndStatusAndCourseTeacherId(7L, ClassStudentStatus.ACTIVE, 1L))
                .thenReturn(true);

        assertDoesNotThrow(() -> accessService.requireStudentViewer(1L, 7L));
    }

    @Test
    void studentViewerRejectsTeacherWithoutTheStudent() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).role(Role.TEACHER).build()));

        AppException error = assertThrows(AppException.class, () -> accessService.requireStudentViewer(1L, 7L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void studentViewerAllowsAdmin() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).role(Role.ADMIN).build()));

        assertDoesNotThrow(() -> accessService.requireStudentViewer(2L, 7L));
    }

    @Test
    void studentViewerRejectsStudents() {
        when(userRepository.findById(8L)).thenReturn(Optional.of(User.builder().id(8L).role(Role.STUDENT).build()));

        AppException error = assertThrows(AppException.class, () -> accessService.requireStudentViewer(8L, 7L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void rejectsInactiveEnrollment() {
        Course course = Course.builder().id(10L).isActive(true).build();
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.INACTIVE).build()));

        AppException error = assertThrows(AppException.class,
                () -> accessService.requireActiveStudent(7L, course));

        assertEquals(ErrorCode.STUDENT_NOT_IN_COURSE, error.getErrorCode());
    }

    @Test
    void contentClosesTheMomentThePlanLapses() {
        Course course = Course.builder().id(10L).isActive(true).requiredPlan(PlanName.PRO_MAX).build();
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.ACTIVE).build()));
        when(planAccessService.canAttend(7L, PlanName.PRO_MAX)).thenReturn(false);

        AppException error = assertThrows(AppException.class, () -> accessService.requireActiveStudent(7L, course));

        assertEquals(ErrorCode.STUDENT_PLAN_TOO_LOW, error.getErrorCode());
    }

    @Test
    void activeStudentWithACoveringPlanGetsIn() {
        Course course = Course.builder().id(10L).isActive(true).requiredPlan(PlanName.PREMIUM).build();
        CourseStudent enrollment = CourseStudent.builder().status(ClassStudentStatus.ACTIVE).build();
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L)).thenReturn(Optional.of(enrollment));
        when(planAccessService.canAttend(7L, PlanName.PREMIUM)).thenReturn(true);

        assertSame(enrollment, accessService.requireActiveStudent(7L, course));
    }

    @Test
    void aFormerStudentOfAnEndedCourseReadsWithoutAPlanButOnlyIfTheyWereActive() {
        Course ended = Course.builder().id(10L).isActive(true).status(CourseStatus.ENDED)
                .requiredPlan(PlanName.PREMIUM).teacher(User.builder().id(1L).build()).build();
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.STUDENT).build()));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.ACTIVE).build()));

        accessService.requireAlumniViewer(7L, ended);
        org.mockito.Mockito.verifyNoInteractions(planAccessService);

        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.INACTIVE).build()));
        assertEquals(ErrorCode.COURSE_ACCESS_DENIED,
                assertThrows(AppException.class, () -> accessService.requireAlumniViewer(7L, ended)).getErrorCode());
    }

    @Test
    void aRunningCourseStillNeedsTheCurrentPlanEvenForReadingAsAnAlumniViewer() {
        Course running = Course.builder().id(10L).isActive(true).status(CourseStatus.IN_PROGRESS)
                .requiredPlan(PlanName.PREMIUM).teacher(User.builder().id(1L).build()).build();
        when(userRepository.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.STUDENT).build()));
        when(courseStudentRepository.findByCourseIdAndStudentId(10L, 7L))
                .thenReturn(Optional.of(CourseStudent.builder().status(ClassStudentStatus.ACTIVE).build()));
        when(planAccessService.canAttend(7L, PlanName.PREMIUM)).thenReturn(false);

        assertEquals(ErrorCode.STUDENT_PLAN_TOO_LOW,
                assertThrows(AppException.class, () -> accessService.requireAlumniViewer(7L, running)).getErrorCode());
    }
}
