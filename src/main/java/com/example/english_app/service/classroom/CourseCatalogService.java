package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.CourseCatalogItemResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseCtaAction;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.EnrollmentEligibilityService.EnrollmentFacts;
import com.example.english_app.service.classroom.EnrollmentEligibilityService.EnrollmentVerdict;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Promotional course listing for every student, BASIC included (unlike {@code /available}, which only lists what the
 * student may enroll in). It never grants access: it only tells the client which button to show, using the same
 * {@link EnrollmentEligibilityService#evaluate} rules as the enrollment POST.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CourseCatalogService {

    static final int SHORT_DESCRIPTION_FALLBACK_LENGTH = 200;

    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final PlanAccessService planAccessService;
    private final EnrollmentEligibilityService eligibilityService;

    public PageResponse<CourseCatalogItemResponse> getCatalog(Long studentId, Pageable pageable) {
        User student = userRepository.findById(studentId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        eligibilityService.requireActiveStudentAccount(student);
        PlanName studentPlan = planAccessService.currentPlan(studentId);
        CefrLevel studentCefr = eligibilityService.resolveStudentCefr(studentId);
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);

        Set<Long> memberOf = new HashSet<>(courseStudentRepository.findActiveCourseIdsByStudentId(studentId));
        List<Course> visible = courseRepository.findEligibleForEnrollmentWithTeacher().stream()
                .filter(c -> isPromotable(c, today))
                .filter(c -> !memberOf.contains(c.getId()))
                .toList();

        List<Long> courseIds = visible.stream().map(Course::getId).toList();
        Map<Long, Long> activeCounts = eligibilityService.loadActiveCounts(courseIds);
        Map<Long, EnrollmentRequest> requests = eligibilityService.relevantRequestsByCourse(studentId, courseIds);
        long openRequestCount = eligibilityService.countOpenRequests(studentId);

        Map<Long, Short> featuredOrder = new HashMap<>();
        visible.forEach(c -> featuredOrder.put(c.getId(), c.getFeaturedOrder() != null ? c.getFeaturedOrder() : Short.MAX_VALUE));

        List<CourseCatalogItemResponse> items = visible.stream()
                .map(c -> toItem(c, studentPlan, studentCefr, today, activeCounts.getOrDefault(c.getId(), 0L),
                        requests.get(c.getId()), openRequestCount))
                .sorted(Comparator
                        .comparing((CourseCatalogItemResponse i) -> !i.isFeatured())
                        .thenComparing(i -> featuredOrder.get(i.getId()))
                        .thenComparing(i -> !i.isCefrMatch())
                        .thenComparing(CourseCatalogItemResponse::isFull)
                        .thenComparing(CourseCatalogItemResponse::getId))
                .toList();

        int from = (int) Math.min(pageable.getOffset(), items.size());
        int to = Math.min(from + pageable.getPageSize(), items.size());
        int totalPages = (int) Math.ceil(items.size() / (double) pageable.getPageSize());
        return PageResponse.<CourseCatalogItemResponse>builder()
                .currentPage(pageable.getPageNumber())
                .pageSize(pageable.getPageSize())
                .totalPages(totalPages)
                .totalElements(items.size())
                .content(items.subList(from, to))
                .build();
    }

    /** Active, still-running or upcoming-enrollment courses: open now, or opening later. Closed ones are hidden. */
    private boolean isPromotable(Course course, LocalDate today) {
        if (eligibilityService.isCourseOpenForEnrollment(course, today, false)) {
            return true;
        }
        boolean notEnded = course.getEndDate() == null || !today.isAfter(course.getEndDate());
        return notEnded && course.getEnrollmentOpenAt() != null && today.isBefore(course.getEnrollmentOpenAt());
    }

    private CourseCatalogItemResponse toItem(Course course, PlanName studentPlan, CefrLevel studentCefr, LocalDate today,
                                             long activeStudents, EnrollmentRequest request, long openRequestCount) {
        PlanName requiredPlan = eligibilityService.normalizeRequiredPlan(course.getRequiredPlan());
        boolean planEligible = studentPlan != null && studentPlan.covers(requiredPlan);
        int maxStudents = eligibilityService.effectiveMaxStudents(course);
        long seatsLeft = Math.max(0L, maxStudents - activeStudents);
        boolean hasOpenRequest = request != null && EnrollmentEligibilityService.isOpen(request.getStatus());

        EnrollmentVerdict verdict = eligibilityService.evaluate(course, today,
                new EnrollmentFacts(planEligible, activeStudents, false, hasOpenRequest, openRequestCount));

        User teacher = course.getTeacher();
        return CourseCatalogItemResponse.builder()
                .id(course.getId())
                .name(course.getName())
                .shortDescription(shortDescriptionOf(course))
                .thumbnailUrl(course.getThumbnailUrl())
                .cefrTarget(course.getCefrTarget())
                .requiredPlan(requiredPlan)
                .status(course.getStatus())
                .featured(Boolean.TRUE.equals(course.getIsFeatured()))
                .teacher(teacher == null ? null : CourseCatalogItemResponse.Teacher.builder()
                        .id(teacher.getId())
                        .fullName(teacher.getFullName())
                        .avatarUrl(teacher.getAvatarUrl())
                        .build())
                .enrollmentOpenAt(course.getEnrollmentOpenAt())
                .enrollmentCloseAt(course.getEnrollmentCloseAt())
                .startDate(course.getStartDate())
                .endDate(course.getEndDate())
                .maxStudents(maxStudents)
                .seatsLeft(seatsLeft)
                .full(seatsLeft == 0L)
                .planEligible(planEligible)
                .cefrMatch(eligibilityService.matchesCefrRange(studentCefr, course.getCefrTarget()))
                .requestStatus(request != null ? request.getStatus().name() : "NONE")
                .requestId(request != null ? request.getId() : null)
                .cta(toCta(course, verdict, request, requiredPlan, today))
                .build();
    }

    private CourseCatalogItemResponse.Cta toCta(Course course, EnrollmentVerdict verdict, EnrollmentRequest request,
                                                PlanName requiredPlan, LocalDate today) {
        // An open request always wins so the student can find and cancel it, whatever else changed since.
        if (request != null && EnrollmentEligibilityService.isOpen(request.getStatus())) {
            String label = request.getStatus() == EnrollmentRequestStatus.WAITLISTED
                    ? "Bạn đang trong danh sách chờ" : "Yêu cầu đang chờ duyệt";
            return cta(CourseCtaAction.VIEW_REQUEST, label);
        }
        if (verdict.canRequest()) {
            return cta(CourseCtaAction.REQUEST_ENROLLMENT, "Đăng ký tham gia");
        }
        ErrorCode blocker = verdict.blocker();
        if (blocker == ErrorCode.COURSE_PLAN_REQUIRED) {
            return cta(CourseCtaAction.UPGRADE_PLAN, "Nâng cấp gói " + planLabel(requiredPlan) + " để đăng ký");
        }
        String label = switch (blocker) {
            case COURSE_FULL -> "Khóa học đã đủ chỗ";
            case COURSE_CLOSED -> course.getEnrollmentOpenAt() != null && today.isBefore(course.getEnrollmentOpenAt())
                    ? "Chưa mở đăng ký" : "Đã đóng đăng ký";
            case TOO_MANY_ENROLLMENT_REQUESTS -> "Bạn đã đạt giới hạn yêu cầu đang chờ";
            default -> "Chưa thể đăng ký";
        };
        return cta(CourseCtaAction.NOT_AVAILABLE, label);
    }

    private static CourseCatalogItemResponse.Cta cta(CourseCtaAction action, String label) {
        return CourseCatalogItemResponse.Cta.builder().action(action).label(label).build();
    }

    private static String planLabel(PlanName plan) {
        return plan == PlanName.PRO_MAX ? "Pro Max" : "Premium";
    }

    private static String shortDescriptionOf(Course course) {
        String teaser = course.getShortDescription();
        if (teaser != null && !teaser.isBlank()) {
            return teaser;
        }
        String description = course.getDescription();
        if (description == null || description.isBlank()) {
            return null;
        }
        String flat = description.strip().replaceAll("\\s+", " ");
        return flat.length() <= SHORT_DESCRIPTION_FALLBACK_LENGTH
                ? flat
                : flat.substring(0, SHORT_DESCRIPTION_FALLBACK_LENGTH - 1).stripTrailing() + "…";
    }
}
