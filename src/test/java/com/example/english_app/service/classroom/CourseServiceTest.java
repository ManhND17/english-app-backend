package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.CourseRequest;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CourseServiceTest {
    @Test void courseWithDependentDataCannotBeDeleted() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        CourseService service = new CourseService(mock(UserRepository.class), repository, courseStudentRepository, mock(ClassroomMapper.class), mock(CourseAccessService.class));
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(Course.builder().id(1L).build()));
        when(repository.hasDependentData(1L)).thenReturn(true);
        AppException error = assertThrows(AppException.class, () -> service.deleteCourse(1L));
        assertEquals(ErrorCode.CLASSROOM_RESOURCE_IN_USE, error.getErrorCode());
        verify(repository, never()).delete(any());
    }

    @Test void courseWithStudentsCannotBeDeactivated() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        CourseService service = new CourseService(mock(UserRepository.class), repository, courseStudentRepository, mock(ClassroomMapper.class), mock(CourseAccessService.class));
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
        CourseService service = new CourseService(mock(UserRepository.class), repository, courseStudentRepository, mapper, mock(CourseAccessService.class));
        Course course = Course.builder().id(1L).isActive(true).build();
        when(repository.findById(1L)).thenReturn(Optional.of(course));
        // Only students who left or are suspended remain: they do not block it.
        when(courseStudentRepository.existsByCourseIdAndStatus(1L, ClassStudentStatus.ACTIVE)).thenReturn(false);
        when(repository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deactivate(1L);
        assertFalse(course.getIsActive());
        verify(repository).save(course);
    }

    @Test void turningACourseOffThroughUpdateFollowsTheSameRule() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseStudentRepository courseStudentRepository = mock(CourseStudentRepository.class);
        CourseService service = new CourseService(mock(UserRepository.class), repository, courseStudentRepository, mock(ClassroomMapper.class), mock(CourseAccessService.class));
        when(repository.findById(1L)).thenReturn(Optional.of(Course.builder().id(1L).isActive(true).build()));
        when(courseStudentRepository.existsByCourseIdAndStatus(1L, ClassStudentStatus.ACTIVE)).thenReturn(true);
        CourseRequest request = new CourseRequest();
        request.setIsActive(false);

        AppException error = assertThrows(AppException.class, () -> service.updateCourse(1L, request));
        assertEquals(ErrorCode.COURSE_HAS_STUDENTS, error.getErrorCode());
        verify(repository, never()).save(any());
    }

    @Test void getCourseChecksTeacherOwnership() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseAccessService access = mock(CourseAccessService.class);
        ClassroomMapper mapper = mock(ClassroomMapper.class);
        CourseService service = new CourseService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class), mapper, access);
        Course course = Course.builder().id(4L).build();
        when(repository.findById(4L)).thenReturn(Optional.of(course));
        service.getCourse(9L, 4L);
        verify(access).requireTeacherOrAdmin(9L, course);
        verify(mapper).toCourseResponse(course);
    }

    @Test void getCourseRejectsUnknownId() {
        CourseRepository repository = mock(CourseRepository.class);
        CourseService service = new CourseService(mock(UserRepository.class), repository, mock(CourseStudentRepository.class), mock(ClassroomMapper.class), mock(CourseAccessService.class));
        when(repository.findById(4L)).thenReturn(Optional.empty());
        AppException error = assertThrows(AppException.class, () -> service.getCourse(9L, 4L));
        assertEquals(ErrorCode.COURSE_NOT_FOUND, error.getErrorCode());
    }
}
