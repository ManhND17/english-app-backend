package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PlanAccessService;

@ExtendWith(MockitoExtension.class)
class CourseWeekPublishServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseWeekRepository courseWeekRepository;
    @Mock private CourseWeekActivityRepository courseWeekActivityRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private AssignmentSubmissionRepository assignmentSubmissionRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private CourseWeekService courseWeekService;
    @Mock private VocabularyAssignmentService vocabularyAssignmentService;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private PlanAccessService planAccessService;
    @Mock private NotificationOutboxService notificationOutboxService;

    @InjectMocks private CourseWeekPublishService publishService;

    private Course course;
    private CourseWeek week;
    private User teacher;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(1L).fullName("Teacher A").build();
        course = Course.builder()
                .id(10L)
                .name("Course 10")
                .teacher(teacher)
                .status(CourseStatus.IN_PROGRESS)
                .build();

        week = CourseWeek.builder()
                .id(100L)
                .course(course)
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 10))
                .status(CourseWeekStatus.DRAFT)
                .build();
    }

    @Test
    void testPublishWeek_GeneratesAssignmentsCorrectly() {
        CourseWeekActivity readingActivity = CourseWeekActivity.builder()
                .id(20L)
                .week(week)
                .dayOfWeek((short) 1) // Monday
                .activityType(CourseActivityType.READING)
                .refId(5L)
                .title("Reading Day 1")
                .build();

        CourseWeekActivity vocabularyActivity = CourseWeekActivity.builder()
                .id(21L)
                .week(week)
                .dayOfWeek((short) 2) // Tuesday
                .activityType(CourseActivityType.VOCABULARY)
                .refId(7L)
                .title("Vocabulary Day 2")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(week));
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(100L))
                .thenReturn(List.of(readingActivity, vocabularyActivity));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(invocation -> {
            Assignment saved = invocation.getArgument(0);
            saved.setId(88L);
            return saved;
        });
        when(courseWeekRepository.save(any(CourseWeek.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(courseWeekService.mapToResponse(any(CourseWeek.class))).thenReturn(
                CourseWeekResponse.builder().id(100L).status(CourseWeekStatus.PUBLISHED).build()
        );

        CourseWeekResponse response = publishService.publishWeek(10L, 100L, 1L);

        assertNotNull(response);
        assertEquals(CourseWeekStatus.PUBLISHED, response.getStatus());

        // Verify assignment generation
        ArgumentCaptor<Assignment> captor = ArgumentCaptor.forClass(Assignment.class);
        verify(assignmentRepository, times(2)).save(captor.capture());

        List<Assignment> generated = captor.getAllValues();
        assertEquals(2, generated.size());

        // Check module types
        assertEquals(ModuleType.READING, generated.get(0).getModuleType());
        assertEquals(ModuleType.VOCABULARY, generated.get(1).getModuleType());

        // Check availableFrom is set to the day's start
        assertEquals(LocalDate.of(2026, 11, 10).atStartOfDay(), generated.get(0).getAvailableFrom());
        assertEquals(LocalDate.of(2026, 11, 11).atStartOfDay(), generated.get(1).getAvailableFrom());

        // Check deadline is Sunday 23:59:59
        assertEquals(LocalDate.of(2026, 11, 16).atTime(23, 59, 59), generated.get(0).getDeadlineAt());
    }

    @Test
    void testPublishWeek_Idempotent_DoesNotDuplicateAssignments() {
        Assignment existing = Assignment.builder().id(88L).build();
        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(20L)
                .week(week)
                .dayOfWeek((short) 1)
                .activityType(CourseActivityType.READING)
                .refId(5L)
                .title("Reading")
                .assignment(existing)
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(week));
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(100L))
                .thenReturn(List.of(activity));
        when(assignmentSubmissionRepository.existsByAssignmentId(88L)).thenReturn(false);
        when(courseWeekRepository.save(any(CourseWeek.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(courseWeekService.mapToResponse(any(CourseWeek.class))).thenReturn(
                CourseWeekResponse.builder().id(100L).status(CourseWeekStatus.PUBLISHED).build()
        );

        publishService.publishWeek(10L, 100L, 1L);

        // Should not insert a new assignment, only update the existing one
        verify(assignmentRepository, times(1)).save(existing);
        verify(courseWeekActivityRepository, never()).save(activity);
    }
}

