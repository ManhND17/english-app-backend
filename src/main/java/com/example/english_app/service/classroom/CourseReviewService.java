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
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseReviewRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourseReviewService {

    private final CourseReviewRepository courseReviewRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final CourseAccessService courseAccessService;
    private final CourseReviewStatsService courseReviewStatsService;
    private final AiCourseReviewService aiCourseReviewService;
    private final NotificationOutboxService notificationOutboxService;

    @Transactional(readOnly = true)
    public List<CourseReviewResponse> getPendingReviewsForTeacher(Long teacherId) {
        List<CourseReview> reviews = courseReviewRepository.findByCourseTeacherIdAndStatusInOrderByDueAtAsc(
                teacherId, List.of(CourseReviewStatus.PENDING, CourseReviewStatus.DRAFT));
        return reviews.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<CourseReviewResponse> getReviewsForCoursePeriod(
            Long courseId, CourseReviewPeriodType periodType, Integer periodIndex, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        if (course.getRequiredPlan() != PlanName.PRO_MAX) {
            throw ErrorCode.REVIEW_NOT_ALLOWED.toException();
        }

        List<CourseReview> reviews;
        if (periodType != null && periodIndex != null) {
            reviews = courseReviewRepository.findByCourseIdAndPeriodTypeAndPeriodIndexOrderByStudentIdAsc(
                    courseId, periodType, periodIndex.shortValue());
        } else {
            reviews = courseReviewRepository.findByCourseIdOrderByPeriodTypeAscPeriodIndexAscStudentIdAsc(courseId);
        }

        return reviews.stream().map(this::toResponse).toList();
    }

    @Transactional
    public CourseReviewResponse saveReviewDraft(
            Long courseId, Long reviewId, SaveCourseReviewRequest request, Long teacherId) {
        Course course = findCourseOrThrow(courseId);
        User actor = courseAccessService.requireTeacherOrAdmin(teacherId, course);

        if (course.getRequiredPlan() != PlanName.PRO_MAX) {
            throw ErrorCode.REVIEW_NOT_ALLOWED.toException();
        }

        CourseReview review = findReviewOrThrow(reviewId, courseId);
        if (review.getStatus() == CourseReviewStatus.PUBLISHED) {
            throw ErrorCode.REVIEW_ALREADY_PUBLISHED.toException();
        }

        if (request.getOverallRating() != null) {
            if (request.getOverallRating() < 1 || request.getOverallRating() > 5) {
                throw ErrorCode.REVIEW_RATING_INVALID.toException();
            }
            review.setOverallRating(request.getOverallRating().shortValue());
        }

        if (request.getSkillRatings() != null) {
            review.setSkillRatings(request.getSkillRatings());
        }

        if (request.getCommentText() != null) {
            review.setCommentText(request.getCommentText().trim());
        }

        if (request.getCommentAudioUrl() != null) {
            review.setCommentAudioUrl(request.getCommentAudioUrl().trim());
        }

        review.setReviewer(actor);
        review.setStatus(CourseReviewStatus.DRAFT);

        // Ensure stats snapshot is initialized
        if (review.getStatsSnapshot() == null || review.getStatsSnapshot().isEmpty()) {
            review.setStatsSnapshot(courseReviewStatsService.aggregatePeriodStats(
                    courseId, review.getStudent().getId(), review.getPeriodStart(), review.getPeriodEnd()
            ));
        }

        return toResponse(courseReviewRepository.save(review));
    }

    @Transactional
    public CourseReviewResponse publishReview(Long courseId, Long reviewId, Long teacherId) {
        Course course = findCourseOrThrow(courseId);
        User actor = courseAccessService.requireTeacherOrAdmin(teacherId, course);

        if (course.getRequiredPlan() != PlanName.PRO_MAX) {
            throw ErrorCode.REVIEW_NOT_ALLOWED.toException();
        }

        CourseReview review = findReviewOrThrow(reviewId, courseId);
        if (review.getStatus() == CourseReviewStatus.PUBLISHED) {
            throw ErrorCode.REVIEW_ALREADY_PUBLISHED.toException();
        }

        if (review.getOverallRating() == null || review.getOverallRating() < 1 || review.getOverallRating() > 5) {
            throw ErrorCode.REVIEW_RATING_INVALID.toException();
        }

        if (review.getCommentText() == null || review.getCommentText().isBlank()) {
            throw ErrorCode.REVIEW_NOT_ALLOWED.toException();
        }

        // Finalize stats snapshot if missing
        if (review.getStatsSnapshot() == null || review.getStatsSnapshot().isEmpty()) {
            review.setStatsSnapshot(courseReviewStatsService.aggregatePeriodStats(
                    courseId, review.getStudent().getId(), review.getPeriodStart(), review.getPeriodEnd()
            ));
        }

        review.setStatus(CourseReviewStatus.PUBLISHED);
        review.setPublishedAt(LocalDateTime.now());
        review.setReviewer(actor);

        CourseReview saved = courseReviewRepository.save(review);

        // Notify student
        String periodLabel = switch (saved.getPeriodType()) {
            case WEEK -> "Tuần " + saved.getPeriodIndex();
            case BLOCK -> "Khối " + saved.getPeriodIndex();
            case FINAL -> "cuối khóa";
        };

        notificationOutboxService.enqueue(
                saved.getStudent().getId(),
                NotificationType.TEACHER_COMMENT,
                "Giáo viên đã gửi nhận xét " + periodLabel,
                "Giáo viên " + actor.getFullName() + " đã gửi nhận xét đánh giá cho bạn tại khóa học " + course.getName() + ".",
                "course-review-published:" + saved.getId(),
                NotificationOutboxService.target("COURSE", course.getId().toString())
        );

        return toResponse(saved);
    }

    @Transactional
    public List<CourseReviewResponse> generateAiDrafts(Long courseId, AiDraftReviewRequest request, Long teacherId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireTeacherOrAdmin(teacherId, course);

        if (course.getRequiredPlan() != PlanName.PRO_MAX) {
            throw ErrorCode.REVIEW_NOT_ALLOWED.toException();
        }

        Short targetPeriodIndex = request.getPeriodIndex() != null ? request.getPeriodIndex().shortValue() : null;
        List<CourseReview> reviews = courseReviewRepository.findByCourseIdAndPeriodTypeAndPeriodIndexOrderByStudentIdAsc(
                courseId, request.getPeriodType(), targetPeriodIndex);

        if (request.getStudentIds() != null && !request.getStudentIds().isEmpty()) {
            Set<Long> targetIds = new HashSet<>(request.getStudentIds());
            reviews = reviews.stream().filter(r -> targetIds.contains(r.getStudent().getId())).toList();
        }

        List<CourseReviewResponse> results = new ArrayList<>();
        for (CourseReview r : reviews) {
            if (r.getStatus() != CourseReviewStatus.PUBLISHED) {
                CourseReview updated = aiCourseReviewService.generateDraftReview(r);
                results.add(toResponse(updated));
            } else {
                results.add(toResponse(r));
            }
        }
        return results;
    }

    @Transactional(readOnly = true)
    public List<OverdueReviewSummaryResponse> getOverdueReviewsForAdmin(Long adminId) {
        courseAccessService.requireAdmin(adminId);
        LocalDateTime now = LocalDateTime.now();

        List<CourseReview> overdue = courseReviewRepository.findAllOverdueReviews(
                List.of(CourseReviewStatus.PENDING, CourseReviewStatus.DRAFT), now);

        return overdue.stream().map(r -> {
            long daysOverdue = Math.max(1, Duration.between(r.getDueAt(), now).toDays());
            User teacher = r.getCourse().getTeacher();
            return OverdueReviewSummaryResponse.builder()
                    .reviewId(r.getId())
                    .courseId(r.getCourse().getId())
                    .courseName(r.getCourse().getName())
                    .teacherId(teacher != null ? teacher.getId() : null)
                    .teacherName(teacher != null ? teacher.getFullName() : "Chưa phân công")
                    .teacherEmail(teacher != null ? teacher.getEmail() : null)
                    .studentId(r.getStudent().getId())
                    .studentName(r.getStudent().getFullName())
                    .periodType(r.getPeriodType())
                    .periodIndex(r.getPeriodIndex() != null ? r.getPeriodIndex().intValue() : null)
                    .dueAt(r.getDueAt())
                    .daysOverdue(daysOverdue)
                    .build();
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<CourseReviewResponse> getStudentReviews(Long courseId, Long studentId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireAlumniViewer(studentId, course);

        return courseReviewRepository
                .findByCourseIdAndStudentIdAndStatusOrderByPublishedAtDesc(courseId, studentId, CourseReviewStatus.PUBLISHED)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public CourseReviewResponse toResponse(CourseReview review) {
        LocalDateTime now = LocalDateTime.now();
        boolean isOverdue = review.getStatus() != CourseReviewStatus.PUBLISHED && review.getDueAt().isBefore(now);
        long daysRemaining = isOverdue ? 0 : Math.max(0, Duration.between(now, review.getDueAt()).toDays());

        User student = review.getStudent();
        User reviewer = review.getReviewer();

        return CourseReviewResponse.builder()
                .id(review.getId())
                .courseId(review.getCourse().getId())
                .courseName(review.getCourse().getName())
                .studentId(student.getId())
                .studentName(student.getFullName())
                .studentEmail(student.getEmail())
                .studentAvatarUrl(student.getAvatarUrl())
                .periodType(review.getPeriodType())
                .periodIndex(review.getPeriodIndex() != null ? review.getPeriodIndex().intValue() : null)
                .periodStart(review.getPeriodStart())
                .periodEnd(review.getPeriodEnd())
                .dueAt(review.getDueAt())
                .status(review.getStatus())
                .overallRating(review.getOverallRating() != null ? review.getOverallRating().intValue() : null)
                .skillRatings(review.getSkillRatings())
                .commentText(review.getCommentText())
                .commentAudioUrl(review.getCommentAudioUrl())
                .statsSnapshot(review.getStatsSnapshot())
                .aiDraft(review.isAiDraft())
                .reviewerId(reviewer != null ? reviewer.getId() : null)
                .reviewerName(reviewer != null ? reviewer.getFullName() : null)
                .publishedAt(review.getPublishedAt())
                .overdueNotifiedAt(review.getOverdueNotifiedAt())
                .daysRemaining(daysRemaining)
                .overdue(isOverdue)
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }

    private Course findCourseOrThrow(Long id) {
        return courseRepository.findById(id).orElseThrow(ErrorCode.COURSE_NOT_FOUND::toException);
    }

    private CourseReview findReviewOrThrow(Long reviewId, Long courseId) {
        CourseReview review = courseReviewRepository.findById(reviewId)
                .orElseThrow(ErrorCode.COURSE_REVIEW_NOT_FOUND::toException);
        if (!review.getCourse().getId().equals(courseId)) {
            throw ErrorCode.COURSE_REVIEW_NOT_FOUND.toException();
        }
        return review;
    }
}
