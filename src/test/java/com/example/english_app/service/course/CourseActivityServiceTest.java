package com.example.english_app.service.course;

import com.example.english_app.dto.request.course.MoveCourseWeekActivityRequest;
import com.example.english_app.dto.response.course.CourseWeekActivityResponse;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.repository.course.CourseWeekRepository;
import com.example.english_app.repository.course.TeachingMaterialRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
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
class CourseActivityServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository assignmentSubmissionRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private CourseWeekService courseWeekService;
    @Mock private AssignmentReferenceService referenceService;
    @Mock private TeachingMaterialRepository teachingMaterialRepository;
    @Mock private GrammarPointRepository grammarPointRepository;
    @Mock private VocabularyRepository vocabularyRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private NotificationOutboxService notificationOutboxService;
    @Mock private LiveSessionConflictGuard liveSessionConflictGuard;

    @InjectMocks private CourseActivityService courseActivityService;

    private User teacher;
    private Course course;
    private CourseWeek week1;
    private CourseWeek week2;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(1L).fullName("Teacher A").role(Role.TEACHER).build();
        course = Course.builder()
                .id(10L)
                .name("IELTS")
                .teacher(teacher)
                .status(CourseStatus.IN_PROGRESS)
                .build();
        week1 = CourseWeek.builder()
                .id(101L)
                .course(course)
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9))
                .status(CourseWeekStatus.PUBLISHED)
                .createdBy(teacher)
                .build();
        week2 = CourseWeek.builder()
                .id(102L)
                .course(course)
                .weekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 16))
                .status(CourseWeekStatus.PUBLISHED)
                .createdBy(teacher)
                .build();
    }

    @Test
    void testMoveActivity_CrossWeekPublished_UpdatesWeekDaySortAndAssignmentDates() {
        Assignment assignment = Assignment.builder().id(501L).weekActivityId(201L).build();
        CourseWeekActivity moving = CourseWeekActivity.builder()
                .id(201L)
                .week(week1)
                .dayOfWeek((short) 1)
                .activityType(CourseActivityType.VOCABULARY)
                .title("Travel")
                .sortOrder((short) 0)
                .assignment(assignment)
                .createdBy(teacher)
                .build();
        CourseWeekActivity existingInTarget = CourseWeekActivity.builder()
                .id(202L)
                .week(week2)
                .dayOfWeek((short) 4)
                .sortOrder((short) 0)
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week1));
        when(courseWeekRepository.findById(102L)).thenReturn(Optional.of(week2));
        when(courseWeekActivityRepository.findById(201L)).thenReturn(Optional.of(moving));
        when(assignmentSubmissionRepository.existsByAssignmentId(501L)).thenReturn(false);
        when(courseWeekActivityRepository.findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(102L, (short) 4))
                .thenReturn(List.of(existingInTarget));
        when(courseWeekActivityRepository.findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(101L, (short) 1))
                .thenReturn(List.of(moving));
        when(courseWeekService.mapActivityToResponse(moving)).thenReturn(
                CourseWeekActivityResponse.builder().id(201L).weekId(102L).dayOfWeek((short) 4).sortOrder((short) 0).build()
        );

        MoveCourseWeekActivityRequest request = MoveCourseWeekActivityRequest.builder()
                .targetWeekId(102L)
                .dayOfWeek((short) 4)
                .sortOrder((short) 0)
                .build();

        CourseWeekActivityResponse response = courseActivityService.moveActivity(10L, 101L, 201L, request, 1L);

        assertEquals(102L, response.getWeekId());
        assertEquals(week2, moving.getWeek());
        assertEquals((short) 4, moving.getDayOfWeek());
        assertEquals((short) 0, moving.getSortOrder());
        assertEquals((short) 1, existingInTarget.getSortOrder());
        assertEquals(LocalDate.of(2026, 11, 19).atStartOfDay(), assignment.getAvailableFrom());
        assertEquals(LocalDate.of(2026, 11, 22).atTime(23, 59, 59), assignment.getDeadlineAt());
        verify(assignmentRepository).save(assignment);
    }

    @Test
    void testMoveActivity_FromPublishedToDraft_RemovesUnsubmittedAssignment() {
        week2.setStatus(CourseWeekStatus.DRAFT);
        Assignment assignment = Assignment.builder().id(501L).weekActivityId(201L).build();
        CourseWeekActivity moving = CourseWeekActivity.builder()
                .id(201L)
                .week(week1)
                .dayOfWeek((short) 2)
                .activityType(CourseActivityType.READING)
                .sortOrder((short) 0)
                .assignment(assignment)
                .createdBy(teacher)
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week1));
        when(courseWeekRepository.findById(102L)).thenReturn(Optional.of(week2));
        when(courseWeekActivityRepository.findById(201L)).thenReturn(Optional.of(moving));
        when(assignmentSubmissionRepository.existsByAssignmentId(501L)).thenReturn(false);
        when(courseWeekActivityRepository.findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(102L, (short) 2))
                .thenReturn(List.of());
        when(courseWeekActivityRepository.findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(101L, (short) 2))
                .thenReturn(List.of(moving));
        when(courseWeekService.mapActivityToResponse(moving)).thenReturn(
                CourseWeekActivityResponse.builder().id(201L).weekId(102L).dayOfWeek((short) 2).assignmentId(null).build()
        );

        MoveCourseWeekActivityRequest request = MoveCourseWeekActivityRequest.builder()
                .targetWeekId(102L)
                .dayOfWeek((short) 2)
                .build();

        CourseWeekActivityResponse response = courseActivityService.moveActivity(10L, 101L, 201L, request, 1L);

        assertNull(response.getAssignmentId());
        assertNull(moving.getAssignment());
        assertNull(assignment.getWeekActivityId());
        verify(courseWeekActivityRepository).flush();
        verify(assignmentRepository).delete(assignment);
    }

    @Test
    void testMoveActivity_SameDaySortOrderOnly_AllowedWhenSubmitted() {
        Assignment assignment = Assignment.builder().id(501L).build();
        CourseWeekActivity a1 = CourseWeekActivity.builder()
                .id(201L).week(week1).dayOfWeek((short) 1).sortOrder((short) 0).assignment(assignment).createdBy(teacher).build();
        CourseWeekActivity a2 = CourseWeekActivity.builder()
                .id(202L).week(week1).dayOfWeek((short) 1).sortOrder((short) 1).createdBy(teacher).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week1));
        when(courseWeekActivityRepository.findById(201L)).thenReturn(Optional.of(a1));
        when(courseWeekActivityRepository.findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(101L, (short) 1))
                .thenReturn(List.of(a1, a2));
        when(courseWeekService.mapActivityToResponse(a1)).thenReturn(
                CourseWeekActivityResponse.builder().id(201L).weekId(101L).dayOfWeek((short) 1).sortOrder((short) 1).build()
        );

        MoveCourseWeekActivityRequest request = MoveCourseWeekActivityRequest.builder()
                .targetWeekId(101L)
                .dayOfWeek((short) 1)
                .sortOrder((short) 1)
                .build();

        courseActivityService.moveActivity(10L, 101L, 201L, request, 1L);

        assertEquals((short) 0, a2.getSortOrder());
        assertEquals((short) 1, a1.getSortOrder());
        verify(assignmentSubmissionRepository, never()).existsByAssignmentId(any());
        verify(assignmentRepository, never()).delete(any());
    }

    @Test
    void testMoveActivity_CrossWeekWithSubmissions_ThrowsLocked() {
        Assignment assignment = Assignment.builder().id(501L).build();
        CourseWeekActivity moving = CourseWeekActivity.builder()
                .id(201L).week(week1).dayOfWeek((short) 1).assignment(assignment).createdBy(teacher).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week1));
        when(courseWeekRepository.findById(102L)).thenReturn(Optional.of(week2));
        when(courseWeekActivityRepository.findById(201L)).thenReturn(Optional.of(moving));
        when(assignmentSubmissionRepository.existsByAssignmentId(501L)).thenReturn(true);

        MoveCourseWeekActivityRequest request = MoveCourseWeekActivityRequest.builder()
                .targetWeekId(102L)
                .dayOfWeek((short) 1)
                .build();

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.moveActivity(10L, 101L, 201L, request, 1L));

        assertEquals(ErrorCode.WEEK_ACTIVITY_LOCKED, error.getErrorCode());
    }

    @Test
    void testMoveActivity_UnauthorizedTeacher_ThrowsAccessDenied() {
        CourseWeekActivity adminAdded = CourseWeekActivity.builder()
                .id(201L).week(week1).dayOfWeek((short) 1).createdBy(null).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week1));
        when(courseWeekRepository.findById(102L)).thenReturn(Optional.of(week2));
        when(courseWeekActivityRepository.findById(201L)).thenReturn(Optional.of(adminAdded));
        when(courseAccessService.requirePlanOwner(1L, course, null))
                .thenThrow(ErrorCode.COURSE_ACCESS_DENIED.toException());

        MoveCourseWeekActivityRequest request = MoveCourseWeekActivityRequest.builder()
                .targetWeekId(102L)
                .dayOfWeek((short) 1)
                .build();

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.moveActivity(10L, 101L, 201L, request, 1L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void testMoveActivity_CourseEnded_ThrowsCourseClosed() {
        course.setStatus(CourseStatus.ENDED);
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));

        MoveCourseWeekActivityRequest request = MoveCourseWeekActivityRequest.builder()
                .targetWeekId(102L)
                .dayOfWeek((short) 1)
                .build();

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.moveActivity(10L, 101L, 201L, request, 1L));

        assertEquals(ErrorCode.COURSE_CLOSED, error.getErrorCode());
    }
}
