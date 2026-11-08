package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AdminCourseSuggestionsResponse;
import com.example.english_app.dto.response.classroom.AvailableCourseResponse;
import com.example.english_app.dto.response.classroom.CourseTeacherResponse;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EnrollmentQueryService {

    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final EnrollmentRequestRepository enrollmentRequestRepository;
    private final UserRepository userRepository;
    private final PlanAccessService planAccessService;
    private final EnrollmentEligibilityService eligibilityService;

    public List<AvailableCourseResponse> getAvailableCoursesForStudent(Long studentId) {
        User student = userRepository.findById(studentId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        eligibilityService.requireActiveStudentAccount(student);
        PlanName studentPlan = planAccessService.currentPlan(studentId);
        CefrLevel studentCefr = eligibilityService.resolveStudentCefr(studentId);
        return buildMatchingCourses(studentId, studentPlan, studentCefr);
    }

    public AdminCourseSuggestionsResponse getCourseSuggestionsForAdmin(Long studentId) {
        User student = userRepository.findById(studentId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (student.getRole() != Role.STUDENT || student.getDeletedAt() != null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ gợi ý lớp học cho tài khoản học viên");
        }
        PlanName studentPlan = planAccessService.currentPlan(studentId);
        CefrLevel studentCefr = eligibilityService.resolveStudentCefr(studentId);
        List<AvailableCourseResponse> courses = Boolean.TRUE.equals(student.getIsActive())
                ? buildMatchingCourses(studentId, studentPlan, studentCefr)
                : List.of();
        return AdminCourseSuggestionsResponse.builder()
                .student(AdminCourseSuggestionsResponse.StudentSummary.builder()
                        .id(student.getId())
                        .fullName(student.getFullName())
                        .email(student.getEmail())
                        .avatarUrl(student.getAvatarUrl())
                        .currentPlan(studentPlan)
                        .cefrLevel(studentCefr)
                        .isActive(student.getIsActive())
                        .build())
                .courses(courses)
                .build();
    }

    public PageResponse<EnrollmentRequestResponse> listRequestsForAdmin(
            EnrollmentRequestStatus status, Long courseId, Pageable pageable) {
        Page<EnrollmentRequest> page = enrollmentRequestRepository.filterForAdmin(status, courseId, pageable);
        return PageResponse.of(page, mapRequests(page.getContent()));
    }

    public PageResponse<EnrollmentRequestResponse> listRequestsForStudent(
            Long studentId, EnrollmentRequestStatus status, Pageable pageable) {
        Page<EnrollmentRequest> page = enrollmentRequestRepository.filterForStudent(studentId, status, pageable);
        return PageResponse.of(page, mapRequests(page.getContent()));
    }

    private List<AvailableCourseResponse> buildMatchingCourses(
            Long studentId, PlanName studentPlan, CefrLevel studentCefr) {
        if (studentPlan == null || studentPlan == PlanName.BASIC) {
            return List.of();
        }
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        Set<Long> activeCourseIds = new HashSet<>(courseStudentRepository.findActiveCourseIdsByStudentId(studentId));
        List<Course> matched = courseRepository.findEligibleForEnrollmentWithTeacher().stream()
                .filter(c -> eligibilityService.isCourseOpenForEnrollment(c, today, false))
                .filter(c -> studentPlan.covers(eligibilityService.normalizeRequiredPlan(c.getRequiredPlan())))
                .filter(c -> !activeCourseIds.contains(c.getId()))
                .filter(c -> eligibilityService.matchesCefrRange(studentCefr, c.getCefrTarget()))
                .toList();
        if (matched.isEmpty()) {
            return List.of();
        }

        List<Long> courseIds = matched.stream().map(Course::getId).toList();
        Map<Long, Long> activeCounts = loadActiveCounts(courseIds);
        Map<Long, EnrollmentRequest> latestRequests = new LinkedHashMap<>();
        for (EnrollmentRequest req : enrollmentRequestRepository
                .findByStudentIdAndCourseIdInOrderByIdDesc(studentId, courseIds)) {
            latestRequests.merge(req.getCourse().getId(), req, (existing, incoming) -> {
                if (existing.getStatus() == EnrollmentRequestStatus.PENDING) {
                    return existing;
                }
                if (incoming.getStatus() == EnrollmentRequestStatus.PENDING) {
                    return incoming;
                }
                return existing;
            });
        }

        return matched.stream()
                .map(course -> toAvailableCourseResponse(course, activeCounts, latestRequests.get(course.getId())))
                .sorted(Comparator
                        .comparing(AvailableCourseResponse::isFull)
                        .thenComparingInt(item -> cefrDistance(studentCefr, item.getCefrTarget()))
                        .thenComparing(item -> item.getStatus() != CourseStatus.ENROLLING)
                        .thenComparing(AvailableCourseResponse::getId))
                .toList();
    }

    private AvailableCourseResponse toAvailableCourseResponse(
            Course course, Map<Long, Long> activeCounts, EnrollmentRequest latestReq) {
        int maxStudents = eligibilityService.effectiveMaxStudents(course);
        long activeStudents = activeCounts.getOrDefault(course.getId(), 0L);
        long seatsLeft = Math.max(0L, maxStudents - activeStudents);
        boolean full = seatsLeft == 0L;
        String requestStatus = latestReq != null ? latestReq.getStatus().name() : "NONE";
        boolean canRequest = !full && (latestReq == null || latestReq.getStatus() != EnrollmentRequestStatus.PENDING);

        User teacherEntity = course.getTeacher();
        CourseTeacherResponse teacher = teacherEntity == null ? null : CourseTeacherResponse.builder()
                .id(teacherEntity.getId())
                .fullName(teacherEntity.getFullName())
                .email(teacherEntity.getEmail())
                .avatarUrl(teacherEntity.getAvatarUrl())
                .build();

        return AvailableCourseResponse.builder()
                .id(course.getId())
                .name(course.getName())
                .description(course.getDescription())
                .cefrTarget(course.getCefrTarget())
                .requiredPlan(eligibilityService.normalizeRequiredPlan(course.getRequiredPlan()))
                .status(course.getStatus())
                .teacher(teacher)
                .maxStudents(maxStudents)
                .activeStudents(activeStudents)
                .seatsLeft(seatsLeft)
                .full(full)
                .badgeLabel(full ? "Hết chỗ" : null)
                .canRequest(canRequest)
                .enrollmentOpenAt(course.getEnrollmentOpenAt())
                .enrollmentCloseAt(course.getEnrollmentCloseAt())
                .startDate(course.getStartDate())
                .endDate(course.getEndDate())
                .requestStatus(requestStatus)
                .requestId(latestReq != null ? latestReq.getId() : null)
                .decisionNote(latestReq != null ? latestReq.getDecisionNote() : null)
                .requestedAt(latestReq != null ? latestReq.getCreatedAt() : null)
                .build();
    }

    private List<EnrollmentRequestResponse> mapRequests(List<EnrollmentRequest> requests) {
        if (requests.isEmpty()) {
            return List.of();
        }
        Set<Long> studentIds = new HashSet<>();
        Set<Long> courseIds = new HashSet<>();
        for (EnrollmentRequest req : requests) {
            studentIds.add(req.getStudent().getId());
            courseIds.add(req.getCourse().getId());
        }
        Map<Long, PlanName> studentPlans = planAccessService.currentPlans(studentIds);
        Map<Long, CefrLevel> studentCefrs = eligibilityService.resolveStudentCefrs(studentIds);
        Map<Long, Long> activeCounts = loadActiveCounts(courseIds);

        return requests.stream().map(req -> {
            Course course = req.getCourse();
            User student = req.getStudent();
            int maxStudents = eligibilityService.effectiveMaxStudents(course);
            long activeStudents = activeCounts.getOrDefault(course.getId(), 0L);
            long seatsLeft = Math.max(0L, maxStudents - activeStudents);
            return EnrollmentRequestResponse.builder()
                    .id(req.getId())
                    .courseId(course.getId())
                    .courseName(course.getName())
                    .courseRequiredPlan(eligibilityService.normalizeRequiredPlan(course.getRequiredPlan()))
                    .courseCefrTarget(course.getCefrTarget())
                    .courseStatus(course.getStatus())
                    .courseMaxStudents(maxStudents)
                    .courseActiveStudents(activeStudents)
                    .courseSeatsLeft(seatsLeft)
                    .teacherName(course.getTeacher() != null ? course.getTeacher().getFullName() : null)
                    .studentId(student.getId())
                    .studentName(student.getFullName())
                    .studentEmail(student.getEmail())
                    .studentAvatarUrl(student.getAvatarUrl())
                    .studentCurrentPlan(studentPlans.getOrDefault(student.getId(), PlanName.BASIC))
                    .studentCefrLevel(studentCefrs.get(student.getId()))
                    .status(req.getStatus())
                    .message(req.getMessage())
                    .decisionNote(req.getDecisionNote())
                    .decidedById(req.getDecidedBy() != null ? req.getDecidedBy().getId() : null)
                    .decidedByName(req.getDecidedBy() != null ? req.getDecidedBy().getFullName() : null)
                    .createdAt(req.getCreatedAt())
                    .decidedAt(req.getDecidedAt())
                    .build();
        }).toList();
    }

    private Map<Long, Long> loadActiveCounts(java.util.Collection<Long> courseIds) {
        Map<Long, Long> counts = new LinkedHashMap<>();
        if (!courseIds.isEmpty()) {
            for (CourseStudentRepository.CourseCount row : courseStudentRepository.countActiveByCourseIds(courseIds)) {
                counts.put(row.courseId(), row.total());
            }
        }
        return counts;
    }

    private static int cefrDistance(CefrLevel studentCefr, CefrLevel courseCefr) {
        if (studentCefr == null || courseCefr == null) {
            return 2;
        }
        return Math.abs(studentCefr.ordinal() - courseCefr.ordinal());
    }
}

