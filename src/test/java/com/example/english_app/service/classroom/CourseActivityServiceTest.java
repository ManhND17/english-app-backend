package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.CourseWeekActivityRequest;
import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import com.example.english_app.entity.classroom.TeachingMaterial;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import java.util.List;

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

    @InjectMocks private CourseActivityService courseActivityService;

    private Course course;
    private CourseWeek week;
    private User teacher;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(1L).role(Role.TEACHER).build();
        course = Course.builder()
                .id(10L)
                .requiredPlan(PlanName.PREMIUM)
                .teacher(teacher)
                .status(CourseStatus.IN_PROGRESS)
                .build();
        week = CourseWeek.builder().id(100L).course(course).build();
    }

    @Test
    void testAddActivity_LiveSessionInPremium_Throws9408() {
        CourseWeekActivityRequest request = CourseWeekActivityRequest.builder()
                .dayOfWeek((short) 1)
                .activityType(CourseActivityType.LIVE_SESSION)
                .title("Online meeting")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.addActivity(10L, 100L, request, 1L));

        assertEquals(ErrorCode.LIVE_SESSION_NOT_ALLOWED, error.getErrorCode());
    }

    @Test
    void testAddActivity_MissingRefId_Throws9401() {
        CourseWeekActivityRequest request = CourseWeekActivityRequest.builder()
                .dayOfWeek((short) 1)
                .activityType(CourseActivityType.VOCABULARY)
                .refId(null)
                .title("Vocabulary Day 1")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));
        doThrow(ErrorCode.INVALID_REQUEST.toException()).when(referenceService)
                .validateTarget(ModuleType.VOCABULARY, null);

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.addActivity(10L, 100L, request, 1L));

        assertEquals(ErrorCode.WEEK_ACTIVITY_INVALID, error.getErrorCode());
    }

    @Test
    void materialOfAnotherCourseIsRejected() {
        CourseWeekActivityRequest request = CourseWeekActivityRequest.builder()
                .dayOfWeek((short) 2).activityType(CourseActivityType.MATERIAL).refId(7L).title("Slides").build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));
        when(teachingMaterialRepository.findById(7L)).thenReturn(Optional.of(
                TeachingMaterial.builder().id(7L)
                        .course(Course.builder().id(99L).build()).build()));

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.addActivity(10L, 100L, request, 1L));

        assertEquals(ErrorCode.WEEK_ACTIVITY_INVALID, error.getErrorCode());
    }

    @Test
    void pickedWordsMustBelongToTheTopic() {
        CourseWeekActivityRequest request = CourseWeekActivityRequest.builder()
                .dayOfWeek((short) 1).activityType(CourseActivityType.VOCABULARY).refId(3L)
                .vocabularyIds(List.of(1L, 99L)).title("Words").build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));
        when(vocabularyRepository.findByTopicIdAndStatusOrderById((short) 3,
                VocabularyStatus.PUBLISHED)).thenReturn(List.of(
                Vocabulary.builder().id(1L).build(),
                Vocabulary.builder().id(2L).build()));

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.addActivity(10L, 100L, request, 1L));

        assertEquals(ErrorCode.WEEK_ACTIVITY_INVALID, error.getErrorCode());
    }

    @Test
    void liveSessionNeedsTimeAndLink() {
        course.setRequiredPlan(PlanName.PRO_MAX);
        CourseWeekActivityRequest request = CourseWeekActivityRequest.builder()
                .dayOfWeek((short) 3).activityType(CourseActivityType.LIVE_SESSION).title("Live").build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.addActivity(10L, 100L, request, 1L));

        assertEquals(ErrorCode.WEEK_ACTIVITY_INVALID, error.getErrorCode());
    }

    @Test
    void teacherCannotDeleteAnActivityTheAdminAdded() {
        CourseWeekActivity adminActivity = CourseWeekActivity.builder().id(200L).week(week)
                .createdBy(User.builder().id(9L).role(Role.ADMIN).build()).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));
        when(courseWeekActivityRepository.findById(200L)).thenReturn(Optional.of(adminActivity));
        when(courseAccessService.requirePlanOwner(1L, course, 9L)).thenThrow(ErrorCode.COURSE_ACCESS_DENIED.toException());

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.deleteActivity(10L, 100L, 200L, 1L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
        verify(courseWeekActivityRepository, never()).delete(any());
    }

    @Test
    void testUpdateActivity_LockedWhenHasSubmissions_Throws9402() {
        Assignment assignment = Assignment.builder().id(50L).build();
        CourseWeekActivity activity = CourseWeekActivity.builder()
                .id(20L)
                .week(week)
                .activityType(CourseActivityType.READING)
                .refId(5L)
                .assignment(assignment)
                .build();

        CourseWeekActivityRequest request = CourseWeekActivityRequest.builder()
                .dayOfWeek((short) 2)
                .activityType(CourseActivityType.LISTENING) // Changing activity type
                .refId(6L)
                .title("Changed Reading")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(100L)).thenReturn(Optional.of(week));
        when(courseWeekActivityRepository.findById(20L)).thenReturn(Optional.of(activity));
        when(assignmentSubmissionRepository.existsByAssignmentId(50L)).thenReturn(true);

        AppException error = assertThrows(AppException.class,
                () -> courseActivityService.updateActivity(10L, 100L, 20L, request, 1L));

        assertEquals(ErrorCode.WEEK_ACTIVITY_LOCKED, error.getErrorCode());
    }
}

