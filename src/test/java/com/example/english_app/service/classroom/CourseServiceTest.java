package com.example.english_app.service.classroom;

import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.dto.request.classroom.CourseRequest;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.service.admin.AdminAuditService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CourseServiceTest {
    private static CourseService newService(
            UserRepository userRepository,
            CourseRepository repository,
            CourseStudentRepository courseStudentRepository,
            ClassroomMapper mapper,
            CourseAccessService access,
            EnrollmentLifecycleService lifecycleService) {
        return new CourseService(
                userRepository,
                repository,
                courseStudentRepository,
                mapper,
                access,
                new ClassroomProperties(),
                lifecycleService,
                mock(AdminAuditService.class));
    }

    @Test void courseWithDependentDataCannotBeDeleted() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        CourseService service = newService(mock(UserRepository.class), repository, courseStudentRepository,
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(Course.builder().id(1L).build()));
        when(repository.hasDependentData(1L)).thenReturn(true);
        AppException error = assertThrows(AppException.class, () -> service.deleteCourse(1L));
        assertEquals(ErrorCode.CLASSROOM_RESOURCE_IN_USE, error.getErrorCode());
        verify(repository, never()).delete(any());
    }

    @Test void courseWithStudentsCannotBeDeactivated() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        CourseService service = newService(mock(UserRepository.class), repository, courseStudentRepository,
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        when(repository.findById(1L)).thenReturn(Optional.of(Course.builder().id(1L).isActive(true).build()));
        when(courseStudentRepository.existsByCourseIdAndStatus(1L, ClassStudentStatus.ACTIVE)).thenReturn(true);

        AppException error = assertThrows(AppException.class, () -> service.deactivate(1L));
        assertEquals(ErrorCode.COURSE_HAS_STUDENTS, error.getErrorCode());
        verify(repository, never()).save(any());
    }

    @Test void courseWithoutStudentsCanBeDeactivated() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        ClassroomMapper mapper = mock(ClassroomMapper.class);
        EnrollmentLifecycleService lifecycle = mock(EnrollmentLifecycleService.class);
        CourseService service = newService(mock(UserRepository.class), repository, courseStudentRepository,
                mapper, mock(CourseAccessService.class), lifecycle);
        Course course = Course.builder().id(1L).isActive(true).build();
        when(repository.findById(1L)).thenReturn(Optional.of(course));
        // Only students who left or are suspended remain: they do not block it.
        when(courseStudentRepository.existsByCourseIdAndStatus(1L, ClassStudentStatus.ACTIVE)).thenReturn(false);
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deactivate(1L);
        assertFalse(course.getIsActive());
        verify(repository).save(course);
        verify(lifecycle).cancelPendingForCourse(course, null, EnrollmentLifecycleService.REASON_COURSE_CLOSED);
    }

    @Test void turningACourseOffThroughUpdateFollowsTheSameRule() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        CourseService service = newService(mock(UserRepository.class), repository, courseStudentRepository,
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        when(repository.findById(1L)).thenReturn(Optional.of(Course.builder().id(1L).isActive(true).build()));
        when(courseStudentRepository.existsByCourseIdAndStatus(1L, ClassStudentStatus.ACTIVE)).thenReturn(true);
        CourseRequest request = new CourseRequest();
        request.setIsActive(false);

        AppException error = assertThrows(AppException.class, () -> service.updateCourse(1L, request));
        assertEquals(ErrorCode.COURSE_HAS_STUDENTS, error.getErrorCode());
        verify(repository, never()).save(any());
    }

    @Test void updateCanFeatureAndUnfeatureACourseAndBlankClearsTeaserFields() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseService service = newService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class),
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        Course course = Course.builder().id(1L).isActive(true).shortDescription("old")
                .thumbnailUrl("https://img/x.png").build();
        when(repository.findById(1L)).thenReturn(Optional.of(course));
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        CourseRequest feature = new CourseRequest();
        feature.setIsFeatured(true);
        feature.setFeaturedOrder((short) 2);
        feature.setShortDescription("  ");
        feature.setThumbnailUrl("");
        service.updateCourse(1L, feature);
        assertTrue(course.getIsFeatured());
        assertEquals((short) 2, course.getFeaturedOrder());
        assertNull(course.getShortDescription());
        assertNull(course.getThumbnailUrl());

        CourseRequest unfeature = new CourseRequest();
        unfeature.setIsFeatured(false);
        service.updateCourse(1L, unfeature);
        assertFalse(course.getIsFeatured());
        assertNull(course.getFeaturedOrder());
    }

    @Test void updateWithoutCapacityOrActiveFlagKeepsBothAsTheyWere() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseService service = newService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class),
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        Course course = Course.builder().id(1L).name("Old").maxStudents((short) 12).isActive(false).build();
        when(repository.findById(1L)).thenReturn(Optional.of(course));
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        CourseRequest request = new CourseRequest();
        request.setName("New name");

        service.updateCourse(1L, request);

        assertEquals("New name", course.getName());
        assertEquals((short) 12, course.getMaxStudents());
        assertFalse(course.getIsActive());
    }

    @Test void createWithoutCapacityOrActiveFlagUsesTheConfiguredDefaults() {
        UserRepository users = mock(UserRepository.class);
        CourseRepository repository = mock(CourseRepository.class);
        CourseService service = newService(users, repository, mock(CourseStudentRepository.class),
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        when(users.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).role(Role.TEACHER).build()));
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        CourseRequest request = new CourseRequest();
        request.setName("Fresh");
        request.setTeacherId(7L);

        service.createCourse(request);

        verify(repository).save(argThat((Course saved) -> saved.getMaxStudents() == new ClassroomProperties().getDefaultMaxStudents()
                && Boolean.TRUE.equals(saved.getIsActive())));
    }

    @Test void getCourseChecksTeacherOwnership() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseAccessService access = mock(CourseAccessService.class);
        ClassroomMapper mapper = mock(ClassroomMapper.class);
        CourseService service = newService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class),
                mapper, access, mock(EnrollmentLifecycleService.class));
        Course course = Course.builder().id(4L).build();
        when(repository.findById(4L)).thenReturn(Optional.of(course));
        service.getCourse(9L, 4L);
        verify(access).requireTeacherOrAdmin(9L, course);
        verify(mapper).toCourseResponse(course);
    }

    @Test void getCourseRejectsUnknownId() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseService service = newService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class),
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        when(repository.findById(4L)).thenReturn(Optional.empty());
        AppException error = assertThrows(AppException.class, () -> service.getCourse(9L, 4L));
        assertEquals(ErrorCode.COURSE_NOT_FOUND, error.getErrorCode());
    }

    @Test void creatingCourseWithBasicPlanIsRejected() {
        CourseService service = newService(mock(UserRepository.class), mock(CourseRepository.class),
                mock(CourseStudentRepository.class), mock(ClassroomMapper.class),
                mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        CourseRequest request = new CourseRequest();
        request.setName("Basic Class");
        request.setTeacherId(2L);
        request.setRequiredPlan(PlanName.BASIC);

        AppException error = assertThrows(AppException.class, () -> service.createCourse(request));
        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
    }

    @Test void creatingCourseUsesConfiguredDefaultMaxStudents() {
        UserRepository users = mock(UserRepository.class);
        CourseRepository repository = mock(CourseRepository.class);
        CourseService service = newService(users, repository, mock(CourseStudentRepository.class),
                mock(ClassroomMapper.class), mock(CourseAccessService.class), mock(EnrollmentLifecycleService.class));
        when(users.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).role(Role.TEACHER).build()));
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        CourseRequest request = new CourseRequest();
        request.setName("IELTS B1");
        request.setTeacherId(2L);
        request.setRequiredPlan(PlanName.PREMIUM);

        service.createCourse(request);

        verify(repository).save(argThat(c -> Short.valueOf((short) 30).equals(c.getMaxStudents())));
    }

    @Test void changingStatusToEndedCancelsPendingRequests() {
        CourseRepository repository = mock(CourseRepository.class);
        EnrollmentLifecycleService lifecycle = mock(EnrollmentLifecycleService.class);
        CourseService service = newService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class),
                mock(ClassroomMapper.class), mock(CourseAccessService.class), lifecycle);
        Course course = Course.builder().id(8L).status(CourseStatus.IN_PROGRESS).isActive(true).build();
        when(repository.findById(8L)).thenReturn(Optional.of(course));
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        service.updateStatus(8L, CourseStatus.ENDED);

        verify(lifecycle).cancelPendingForCourse(course, null, EnrollmentLifecycleService.REASON_COURSE_CLOSED);
    }

    @Test void deletingACourseIsRecordedWithItsName() {
        CourseRepository repository = mock(CourseRepository.class);
        AdminAuditService audit = mock(AdminAuditService.class);
        CourseService service = new CourseService(mock(UserRepository.class), repository,
                mock(CourseStudentRepository.class), mock(ClassroomMapper.class), mock(CourseAccessService.class),
                new ClassroomProperties(), mock(EnrollmentLifecycleService.class), audit);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(Course.builder().id(1L).name("IELTS").build()));

        service.deleteCourse(1L);

        verify(audit).record(AdminAuditAction.COURSE_DELETED, 1L, "IELTS", null);
    }
}
