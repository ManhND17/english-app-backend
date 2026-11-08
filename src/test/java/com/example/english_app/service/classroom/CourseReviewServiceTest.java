package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.AiDraftReviewRequest;
import com.example.english_app.dto.request.classroom.SaveCourseReviewRequest;
import com.example.english_app.dto.response.classroom.CourseReviewResponse;
import com.example.english_app.dto.response.classroom.OverdueReviewSummaryResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseReview;
import com.example.english_app.entity.enums.CourseReviewPeriodType;
import com.example.english_app.entity.enums.CourseReviewStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseReviewRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseReviewServiceTest {

    @Mock
    private CourseReviewRepository courseReviewRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CourseAccessService courseAccessService;
    @Mock
    private CourseReviewStatsService courseReviewStatsService;
    @Mock
    private AiCourseReviewService aiCourseReviewService;
    @Mock
    private NotificationOutboxService notificationOutboxService;

    @InjectMocks
    private CourseReviewService courseReviewService;

    private Course proMaxCourse;
    private Course premiumCourse;
    private User teacher;
    private User student;
    private CourseReview pendingReview;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(10L).fullName("Teacher Test").role(Role.TEACHER).build();
        student = User.builder().id(20L).fullName("Student Test").email("student@test.com").role(Role.STUDENT).build();

        proMaxCourse = Course.builder()
                .id(1L)
                .name("IELTS Pro Max")
                .requiredPlan(PlanName.PRO_MAX)
                .teacher(teacher)
                .isActive(true)
                .build();

        premiumCourse = Course.builder()
                .id(2L)
                .name("General English Premium")
                .requiredPlan(PlanName.PREMIUM)
                .teacher(teacher)
                .isActive(true)
                .build();

        pendingReview = CourseReview.builder()
                .id(100L)
                .course(proMaxCourse)
                .student(student)
                .periodType(CourseReviewPeriodType.WEEK)
                .periodIndex((short) 1)
                .periodStart(LocalDate.now().minusDays(7))
                .periodEnd(LocalDate.now().minusDays(1))
                .dueAt(LocalDateTime.now().plusDays(2))
                .status(CourseReviewStatus.PENDING)
                .build();
    }

    @Test
    @DisplayName("getReviewsForCoursePeriod: Throws REVIEW_NOT_ALLOWED for non-PRO_MAX courses")
    void getReviewsForCoursePeriod_nonProMax_throws() {
        when(courseRepository.findById(2L)).thenReturn(Optional.of(premiumCourse));

        assertThatThrownBy(() -> courseReviewService.getReviewsForCoursePeriod(2L, CourseReviewPeriodType.WEEK, 1, 10L))
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode()).isEqualTo(ErrorCode.REVIEW_NOT_ALLOWED));
    }

    @Test
    @DisplayName("saveReviewDraft: Successfully saves draft and sets status to DRAFT")
    void saveReviewDraft_success() {
        when(courseRepository.findById(1L)).thenReturn(Optional.of(proMaxCourse));
        when(courseReviewRepository.findById(100L)).thenReturn(Optional.of(pendingReview));
        when(courseAccessService.requireTeacherOrAdmin(10L, proMaxCourse)).thenReturn(teacher);
        when(courseReviewStatsService.aggregatePeriodStats(anyLong(), anyLong(), any(), any()))
                .thenReturn(Map.of("submittedCount", 5));
        when(courseReviewRepository.save(any(CourseReview.class))).thenAnswer(i -> i.getArgument(0));

        SaveCourseReviewRequest request = SaveCourseReviewRequest.builder()
                .overallRating(4)
                .skillRatings(Map.of("VOCABULARY", 4, "SPEAKING", 3))
                .commentText("Tiến độ học tập rất tốt.")
                .build();

        CourseReviewResponse response = courseReviewService.saveReviewDraft(1L, 100L, request, 10L);

        assertThat(response.getStatus()).isEqualTo(CourseReviewStatus.DRAFT);
        assertThat(response.getOverallRating()).isEqualTo(4);
        assertThat(response.getCommentText()).isEqualTo("Tiến độ học tập rất tốt.");
    }

    @Test
    @DisplayName("publishReview: Successfully publishes review and enqueues notification")
    void publishReview_success() {
        pendingReview.setOverallRating((short) 5);
        pendingReview.setCommentText("Học viên xuất sắc, phát âm chuẩn.");

        when(courseRepository.findById(1L)).thenReturn(Optional.of(proMaxCourse));
        when(courseReviewRepository.findById(100L)).thenReturn(Optional.of(pendingReview));
        when(courseAccessService.requireTeacherOrAdmin(10L, proMaxCourse)).thenReturn(teacher);
        when(courseReviewRepository.save(any(CourseReview.class))).thenAnswer(i -> i.getArgument(0));

        CourseReviewResponse response = courseReviewService.publishReview(1L, 100L, 10L);

        assertThat(response.getStatus()).isEqualTo(CourseReviewStatus.PUBLISHED);
        assertThat(response.getPublishedAt()).isNotNull();

        verify(notificationOutboxService).enqueue(
                eq(student.getId()),
                eq(NotificationType.TEACHER_COMMENT),
                contains("Tuần 1"),
                contains("Teacher Test"),
                anyString(),
                any()
        );
    }

    @Test
    @DisplayName("publishReview: Throws REVIEW_ALREADY_PUBLISHED if already published")
    void publishReview_alreadyPublished_throws() {
        pendingReview.setStatus(CourseReviewStatus.PUBLISHED);

        when(courseRepository.findById(1L)).thenReturn(Optional.of(proMaxCourse));
        when(courseReviewRepository.findById(100L)).thenReturn(Optional.of(pendingReview));
        when(courseAccessService.requireTeacherOrAdmin(10L, proMaxCourse)).thenReturn(teacher);

        assertThatThrownBy(() -> courseReviewService.publishReview(1L, 100L, 10L))
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode()).isEqualTo(ErrorCode.REVIEW_ALREADY_PUBLISHED));
    }

    @Test
    @DisplayName("getOverdueReviewsForAdmin: Returns list with days overdue")
    void getOverdueReviewsForAdmin_success() {
        pendingReview.setDueAt(LocalDateTime.now().minusDays(2));
        when(courseReviewRepository.findAllOverdueReviews(anyCollection(), any(LocalDateTime.class)))
                .thenReturn(List.of(pendingReview));

        List<OverdueReviewSummaryResponse> overdue = courseReviewService.getOverdueReviewsForAdmin(99L);

        assertThat(overdue).hasSize(1);
        assertThat(overdue.get(0).getReviewId()).isEqualTo(100L);
        assertThat(overdue.get(0).getDaysOverdue()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("getStudentReviews: Only returns published reviews")
    void getStudentReviews_returnsPublishedOnly() {
        pendingReview.setStatus(CourseReviewStatus.PUBLISHED);
        when(courseRepository.findById(1L)).thenReturn(Optional.of(proMaxCourse));
        when(courseReviewRepository.findByCourseIdAndStudentIdAndStatusOrderByPublishedAtDesc(
                1L, 20L, CourseReviewStatus.PUBLISHED)).thenReturn(List.of(pendingReview));

        List<CourseReviewResponse> studentReviews = courseReviewService.getStudentReviews(1L, 20L);

        assertThat(studentReviews).hasSize(1);
        assertThat(studentReviews.get(0).getStatus()).isEqualTo(CourseReviewStatus.PUBLISHED);
    }
}
