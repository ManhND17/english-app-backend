package com.example.english_app.service.course;

import java.time.LocalTime;
import java.time.LocalDateTime;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.dto.request.course.UpdateCourseWeekRequest;
import com.example.english_app.dto.request.course.CopyCourseWeekRequest;
import com.example.english_app.dto.request.course.CreateCourseWeekRequest;
import com.example.english_app.dto.request.course.ReorderCourseWeeksRequest;
import com.example.english_app.dto.request.course.SuggestCourseWeekRequest;
import com.example.english_app.dto.response.course.CourseWeekDetailResponse;
import com.example.english_app.dto.response.course.CourseWeekResponse;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.course.TeachingMaterial;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.vocabulary.Topic;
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
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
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
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private TopicRepository topicRepository;
    @Mock private GrammarPointRepository grammarPointRepository;
    @Mock private TeachingMaterialRepository teachingMaterialRepository;
    @Mock private com.example.english_app.repository.course.AssignmentExtensionRepository assignmentExtensionRepository;
    @Mock private LiveSessionConflictGuard liveSessionConflictGuard;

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

    @Test
    void testGetWeekDetails_GroupsActivitiesByWeek() {
        CourseWeek week1 = CourseWeek.builder()
                .id(101L)
                .course(course)
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9))
                .title("Tuần 1: Mở đầu")
                .status(CourseWeekStatus.PUBLISHED)
                .build();
        CourseWeek week2 = CourseWeek.builder()
                .id(102L)
                .course(course)
                .weekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 16))
                .title("Tuần 2: Nâng cao")
                .status(CourseWeekStatus.DRAFT)
                .build();
        CourseWeekActivity act1 = CourseWeekActivity.builder()
                .id(201L)
                .week(week1)
                .dayOfWeek((short) 1)
                .activityType(CourseActivityType.VOCABULARY)
                .title("Từ vựng")
                .sortOrder((short) 0)
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(10L)).thenReturn(List.of(week1, week2));
        when(courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List.of(101L, 102L)))
                .thenReturn(List.of(act1));

        List<CourseWeekDetailResponse> result = courseWeekService.getWeekDetails(10L, 1L);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).getWeek().getActivityCount());
        assertEquals(1, result.get(0).getActivities().size());
        assertEquals(0, result.get(1).getWeek().getActivityCount());
        assertTrue(result.get(1).getActivities().isEmpty());
    }

    @Test
    void testReorderWeeks_SwapsWeekNumbersDatesTitlesAndAssignments() {
        LocalDate nov9 = LocalDate.of(2026, 11, 9);
        LocalDate nov16 = LocalDate.of(2026, 11, 16);
        LocalDate nov23 = LocalDate.of(2026, 11, 23);

        CourseWeek w1 = CourseWeek.builder()
                .id(101L).course(course).weekNumber((short) 1).startDate(nov9)
                .title("Tuần 1: Khởi động").status(CourseWeekStatus.PUBLISHED).createdBy(teacher).build();
        CourseWeek w2 = CourseWeek.builder()
                .id(102L).course(course).weekNumber((short) 2).startDate(nov16)
                .title("Tuần 2: Ngữ pháp").status(CourseWeekStatus.PUBLISHED).createdBy(teacher).build();
        CourseWeek w3 = CourseWeek.builder()
                .id(103L).course(course).weekNumber((short) 3).startDate(nov23)
                .title("Tuần 3: Giao tiếp").status(CourseWeekStatus.DRAFT).createdBy(teacher).build();

        Assignment w2Assignment = Assignment.builder().id(501L).build();
        CourseWeekActivity w2Activity = CourseWeekActivity.builder()
                .id(301L).week(w2).dayOfWeek((short) 3).assignment(w2Assignment).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByCourseIdForUpdate(10L)).thenReturn(List.of(w1, w2, w3));
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(102L))
                .thenReturn(List.of(w2Activity));
        when(assignmentSubmissionRepository.existsByAssignmentId(501L)).thenReturn(false);
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(103L))
                .thenReturn(List.of());

        List<CourseWeekResponse> result = courseWeekService.reorderWeeks(
                10L, new ReorderCourseWeeksRequest(List.of(101L, 103L, 102L)), 1L);

        assertEquals(3, result.size());
        assertEquals(List.of(101L, 103L, 102L), result.stream().map(CourseWeekResponse::getId).toList());

        // Week 1 did not move and kept its position; Weeks 2 & 3 swapped weekNumber, startDate and prefix
        assertEquals((short) 1, w1.getWeekNumber());
        assertEquals(nov9, w1.getStartDate());
        assertEquals((short) 2, w3.getWeekNumber());
        assertEquals(nov16, w3.getStartDate());
        assertEquals("Tuần 2: Giao tiếp", w3.getTitle());
        assertEquals((short) 3, w2.getWeekNumber());
        assertEquals(nov23, w2.getStartDate());
        assertEquals("Tuần 3: Ngữ pháp", w2.getTitle());

        // Assignment moved along with w2 to Nov 23's week (day 3 = Nov 25, Sunday = Nov 29)
        assertEquals(nov23.plusDays(2).atStartOfDay(), w2Assignment.getAvailableFrom());
        assertEquals(nov23.plusDays(6).atTime(23, 59, 59), w2Assignment.getDeadlineAt());

        // Verified 2-pass flush to avoid unique constraint collision on (course_id, week_number)
        InOrder inOrder = inOrder(courseWeekRepository);
        inOrder.verify(courseWeekRepository, times(2)).saveAllAndFlush(any());
        // Week 1 was not moved, so its activities did not need submission checks
        verify(courseWeekActivityRepository, never()).findByWeekIdOrderByDayOfWeekAscSortOrderAsc(101L);
    }

    @Test
    void testReorderWeeks_MovedWeekHasSubmissions_ThrowsHasSubmissions() {
        CourseWeek w1 = CourseWeek.builder()
                .id(101L).course(course).weekNumber((short) 1).startDate(LocalDate.of(2026, 11, 9))
                .title("Tuần 1").createdBy(teacher).build();
        CourseWeek w2 = CourseWeek.builder()
                .id(102L).course(course).weekNumber((short) 2).startDate(LocalDate.of(2026, 11, 16))
                .title("Tuần 2").createdBy(teacher).build();
        Assignment assignment = Assignment.builder().id(99L).build();
        CourseWeekActivity activity = CourseWeekActivity.builder().id(20L).week(w1).assignment(assignment).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByCourseIdForUpdate(10L)).thenReturn(List.of(w1, w2));
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(102L))
                .thenReturn(List.of());
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(101L))
                .thenReturn(List.of(activity));
        when(assignmentSubmissionRepository.existsByAssignmentId(99L)).thenReturn(true);

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.reorderWeeks(10L, new ReorderCourseWeeksRequest(List.of(102L, 101L)), 1L));

        assertEquals(ErrorCode.COURSE_WEEK_HAS_SUBMISSIONS, error.getErrorCode());
        verify(courseWeekRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void testReorderWeeks_MismatchedIds_ThrowsValidationFailed() {
        CourseWeek w1 = CourseWeek.builder().id(101L).course(course).weekNumber((short) 1).build();
        CourseWeek w2 = CourseWeek.builder().id(102L).course(course).weekNumber((short) 2).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByCourseIdForUpdate(10L)).thenReturn(List.of(w1, w2));

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.reorderWeeks(10L, new ReorderCourseWeeksRequest(List.of(101L, 999L)), 1L));

        assertEquals(ErrorCode.VALIDATION_FAILED, error.getErrorCode());
    }

    @Test
    void testReorderWeeks_UnauthorizedOwner_ThrowsAccessDenied() {
        CourseWeek w1 = CourseWeek.builder()
                .id(101L).course(course).weekNumber((short) 1).startDate(LocalDate.of(2026, 11, 9)).build();
        CourseWeek w2 = CourseWeek.builder()
                .id(102L).course(course).weekNumber((short) 2).startDate(LocalDate.of(2026, 11, 16)).build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findByCourseIdForUpdate(10L)).thenReturn(List.of(w1, w2));
        when(courseAccessService.requirePlanOwner(1L, course, null))
                .thenThrow(ErrorCode.COURSE_ACCESS_DENIED.toException());

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.reorderWeeks(10L, new ReorderCourseWeeksRequest(List.of(102L, 101L)), 1L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
    }

    @Test
    void testSuggestWeek_Success() {
        SuggestCourseWeekRequest req = SuggestCourseWeekRequest.builder()
                .startDate(LocalDate.of(2026, 11, 23))
                .weekNumber((short) 2)
                .title("Tuần 2: Môi trường")
                .goal("Nắm vững từ vựng môi trường")
                .topicId(5L)
                .build();

        Topic topic = Topic.builder().id((short) 5).nameVi("Môi trường").nameEn("Environment").build();
        GrammarPoint grammar = GrammarPoint.builder().id((short) 1).nameVi("Hiện tại hoàn thành").nameEn("Present Perfect").build();
        TeachingMaterial mat = TeachingMaterial.builder().id(20L).title("Tài liệu bài đọc").build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseAccessService.requireWeekPlanner(1L, course)).thenReturn(teacher);
        when(courseWeekRepository.existsByCourseIdAndWeekNumber(10L, (short) 2)).thenReturn(false);
        when(topicRepository.findById((short) 5)).thenReturn(Optional.of(topic));
        when(grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(any())).thenReturn(List.of(grammar));
        when(teachingMaterialRepository.findAllByCourseId(10L)).thenReturn(List.of(mat));

        CourseWeek savedWeek = CourseWeek.builder()
                .id(50L)
                .course(course)
                .weekNumber((short) 2)
                .startDate(req.getStartDate())
                .title(req.getTitle())
                .goal(req.getGoal())
                .status(CourseWeekStatus.DRAFT)
                .createdBy(teacher)
                .build();
        when(courseWeekRepository.save(any(CourseWeek.class))).thenReturn(savedWeek);
        when(courseWeekActivityRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        CourseWeekDetailResponse response = courseWeekService.suggestWeek(10L, req, 1L);

        assertNotNull(response);
        assertEquals(50L, response.getWeek().getId());
        assertEquals((short) 2, response.getWeek().getWeekNumber());
        assertEquals(6, response.getActivities().size());
        assertEquals(CourseActivityType.VOCABULARY, response.getActivities().get(0).getActivityType());
        assertEquals(CourseActivityType.GRAMMAR, response.getActivities().get(1).getActivityType());
        assertEquals(CourseActivityType.PRONUNCIATION, response.getActivities().get(2).getActivityType());
        assertEquals(CourseActivityType.READING, response.getActivities().get(3).getActivityType());
        assertEquals(CourseActivityType.SPEAKING, response.getActivities().get(4).getActivityType());
        assertEquals(CourseActivityType.MATERIAL, response.getActivities().get(5).getActivityType());
    }

    @Test
    void testCopyWeek_Success() {
        CourseWeek sourceWeek = CourseWeek.builder()
                .id(101L)
                .course(course)
                .weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9))
                .title("Tuần 1: Giới thiệu bản thân")
                .goal("Tự tin giới thiệu")
                .createdBy(teacher)
                .build();

        CourseWeekActivity sa1 = CourseWeekActivity.builder()
                .id(1L)
                .week(sourceWeek)
                .dayOfWeek((short) 1)
                .activityType(CourseActivityType.VOCABULARY)
                .title("Từ vựng")
                .sortOrder((short) 0)
                .build();

        CopyCourseWeekRequest req = CopyCourseWeekRequest.builder()
                .targetCourseId(10L)
                .targetWeekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 16))
                .title("Tuần 2: Giới thiệu bản thân nâng cao")
                .build();

        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(sourceWeek));
        when(courseAccessService.requireWeekPlanner(1L, course)).thenReturn(teacher);
        when(courseWeekRepository.existsByCourseIdAndWeekNumber(10L, (short) 2)).thenReturn(false);

        CourseWeek targetWeek = CourseWeek.builder()
                .id(102L)
                .course(course)
                .weekNumber((short) 2)
                .startDate(req.getStartDate())
                .title(req.getTitle())
                .goal(sourceWeek.getGoal())
                .status(CourseWeekStatus.DRAFT)
                .createdBy(teacher)
                .build();
        when(courseWeekRepository.save(any(CourseWeek.class))).thenReturn(targetWeek);
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(101L)).thenReturn(List.of(sa1));
        when(courseWeekActivityRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        CourseWeekDetailResponse response = courseWeekService.copyWeek(10L, 101L, req, 1L);

        assertNotNull(response);
        assertEquals(102L, response.getWeek().getId());
        assertEquals((short) 2, response.getWeek().getWeekNumber());
        assertEquals(1, response.getActivities().size());
        assertEquals("Từ vựng", response.getActivities().get(0).getTitle());
    }

    @Test
    void testCopyWeek_CourseClosed_ThrowsException() {
        Course endedCourse = Course.builder().id(10L).status(CourseStatus.ENDED).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(endedCourse));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(CourseWeek.builder().id(101L).course(endedCourse).build()));

        CopyCourseWeekRequest req = CopyCourseWeekRequest.builder()
                .startDate(LocalDate.of(2026, 11, 16))
                .build();

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.copyWeek(10L, 101L, req, 1L));

        assertEquals(ErrorCode.COURSE_CLOSED, error.getErrorCode());
    }

    @Test
    void movingAWeekToAnotherDateMovesItsLiveSessionsAndChecksThemForClashes() {
        CourseWeek week = CourseWeek.builder().id(101L).course(course).weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9)).title("Tuần 1").createdBy(teacher).build();
        CourseWeekActivity live = CourseWeekActivity.builder().id(7L).week(week).dayOfWeek((short) 3)
                .activityType(CourseActivityType.LIVE_SESSION).liveStartsAt(LocalTime.of(19, 0))
                .liveDurationMinutes((short) 90).exactStartsAt(LocalDateTime.of(2026, 11, 11, 19, 0))
                .exactEndsAt(LocalDateTime.of(2026, 11, 11, 20, 30)).build();
        CourseWeekActivity lesson = CourseWeekActivity.builder().id(8L).week(week).dayOfWeek((short) 1)
                .activityType(CourseActivityType.VOCABULARY).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week));
        when(courseWeekRepository.save(week)).thenReturn(week);
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(101L))
                .thenReturn(List.of(lesson, live));

        courseWeekService.updateWeek(10L, 101L, UpdateCourseWeekRequest.builder()
                .startDate(LocalDate.of(2026, 11, 16)).title("Tuần 1").build(), 1L);

        assertEquals(LocalDateTime.of(2026, 11, 18, 19, 0), live.getExactStartsAt());
        assertEquals(LocalDateTime.of(2026, 11, 18, 20, 30), live.getExactEndsAt());
        InOrder order = inOrder(liveSessionConflictGuard, courseWeekActivityRepository);
        order.verify(liveSessionConflictGuard).lockSchedule(course);
        order.verify(courseWeekActivityRepository).saveAllAndFlush(List.of(live));
        order.verify(liveSessionConflictGuard).requireNoConflicts(course, List.of(live));
    }

    @Test
    void movingAWeekOntoABusySlotIsRejected() {
        CourseWeek week = CourseWeek.builder().id(101L).course(course).weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9)).title("Tuần 1").createdBy(teacher).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week));
        when(courseWeekRepository.save(week)).thenReturn(week);
        doThrow(new AppException(ErrorCode.TEACHER_SCHEDULE_CONFLICT)).when(liveSessionConflictGuard)
                .requireNoConflicts(eq(course), anyList());
        UpdateCourseWeekRequest request = UpdateCourseWeekRequest.builder()
                .startDate(LocalDate.of(2026, 11, 16)).title("Tuần 1").build();

        AppException error = assertThrows(AppException.class,
                () -> courseWeekService.updateWeek(10L, 101L, request, 1L));

        assertEquals(ErrorCode.TEACHER_SCHEDULE_CONFLICT, error.getErrorCode());
    }

    @Test
    void renamingAWeekWithoutMovingItLeavesTheScheduleAlone() {
        CourseWeek week = CourseWeek.builder().id(101L).course(course).weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9)).title("Tuần 1").createdBy(teacher).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(week));
        when(courseWeekRepository.save(week)).thenReturn(week);

        courseWeekService.updateWeek(10L, 101L, UpdateCourseWeekRequest.builder()
                .startDate(LocalDate.of(2026, 11, 9)).title("Tuần 1: Ôn tập").build(), 1L);

        verifyNoInteractions(liveSessionConflictGuard);
        verify(courseWeekActivityRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void copiedLiveSessionsAreCheckedForClashesInTheTargetCourse() {
        course.setRequiredPlan(PlanName.PRO_MAX);
        CourseWeek sourceWeek = CourseWeek.builder().id(101L).course(course).weekNumber((short) 1)
                .startDate(LocalDate.of(2026, 11, 9)).title("Tuần 1").createdBy(teacher).build();
        CourseWeekActivity live = CourseWeekActivity.builder().id(7L).week(sourceWeek).dayOfWeek((short) 2)
                .activityType(CourseActivityType.LIVE_SESSION).liveStartsAt(LocalTime.of(19, 0))
                .liveDurationMinutes((short) 60).title("Live").sortOrder((short) 0).build();
        CourseWeek targetWeek = CourseWeek.builder().id(102L).course(course).weekNumber((short) 2)
                .startDate(LocalDate.of(2026, 11, 16)).title("Tuần 2").status(CourseWeekStatus.DRAFT).build();
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(courseWeekRepository.findById(101L)).thenReturn(Optional.of(sourceWeek));
        when(courseAccessService.requireWeekPlanner(1L, course)).thenReturn(teacher);
        when(courseWeekRepository.save(any(CourseWeek.class))).thenReturn(targetWeek);
        when(courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(101L)).thenReturn(List.of(live));
        when(courseWeekActivityRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));
        CopyCourseWeekRequest request = CopyCourseWeekRequest.builder().targetCourseId(10L)
                .targetWeekNumber((short) 2).startDate(LocalDate.of(2026, 11, 16)).build();

        courseWeekService.copyWeek(10L, 101L, request, 1L);

        verify(liveSessionConflictGuard).lockSchedule(course);
        verify(liveSessionConflictGuard).requireNoConflicts(eq(course), argThat(copies -> copies.size() == 1
                && LocalDateTime.of(2026, 11, 17, 19, 0).equals(copies.iterator().next().getExactStartsAt())));
    }
}
