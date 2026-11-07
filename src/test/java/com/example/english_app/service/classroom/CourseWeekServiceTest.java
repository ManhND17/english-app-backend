package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.CreateCourseWeekRequest;
import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseWeekServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository assignmentSubmissionRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private UserRepository userRepository;

    @InjectMocks private CourseWeekService courseWeekService;

    private Course course;
    private User teacher;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(1L).fullName("Teacher A").role(Role.TEACHER).build();
        course = Course.builder()
                .id(10L)
                .name("IELTS Course")
                .teacher(teacher)
                .status(CourseStatus.IN_PROGRESS)
                .build();
    }

    @Test
    void testCreateWeek_Success() {
        CreateCourseWeekRequest request = CreateCourseWeekRequest.builder()
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 10))
                .title("Week 1: Fundamentals")
                .goal("Master unit 1")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseAccessService.requireWeekPlanner(1L, course)).thenReturn(teacher);
        when(courseWeekRepository.existsByCourseIdAndWeekNumber(10L, (short) 1)).thenReturn(false);
        when(courseWeekRepository.save(any(CourseWeek.class))).thenAnswer(invocation -> {
            CourseWeek saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        CourseWeekResponse response = courseWeekService.createWeek(10L, request, 1L);

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals((short) 1, response.getWeekNumber());
        assertEquals(CourseWeekStatus.DRAFT, response.getStatus());
    }

    @Test
    void testCreateWeek_DuplicateWeekNumber_Throws9404() {
        CreateCourseWeekRequest request = CreateCourseWeekRequest.builder()
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 10))
                .title("Week 1")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseAccessService.requireWeekPlanner(1L, course)).thenReturn(teacher);
        when(courseWeekRepository.existsByCourseIdAndWeekNumber(10L, (short) 1)).thenReturn(true);

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.createWeek(10L, request, 1L));

        assertEquals(ErrorCode.COURSE_WEEK_EXISTS, error.getErrorCode());
    }

    @Test
    void testCreateWeek_CourseEnded_Throws9410() {
        course.setStatus(CourseStatus.ENDED);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));

        CreateCourseWeekRequest request = CreateCourseWeekRequest.builder().weekNumber((short) 1).build();

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.createWeek(10L, request, 1L));

        assertEquals(ErrorCode.COURSE_CLOSED, error.getErrorCode());
    }

    @Test
    void testDeleteWeek_HasSubmissions_Throws9405() {
        CourseWeek week = CourseWeek.builder().id(100L).course(course).build();
        Assignment assignment = Assignment.builder().id(50L).build();
        CourseWeekActivity activity = CourseWeekActivity.builder().id(20L).week(week).assignment(assignment).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(100L))
                .thenReturn(List.of(activity));
        when(assignmentSubmissionRepository.existsByAssignmentId(50L)).thenReturn(true);

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.deleteWeek(10L, 100L, 1L));

        assertEquals(ErrorCode.COURSE_WEEK_HAS_SUBMISSIONS, error.getErrorCode());
    }
}

