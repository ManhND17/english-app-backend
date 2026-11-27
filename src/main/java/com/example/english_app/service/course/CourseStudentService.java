package com.example.english_app.service.course;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.CourseProperties;
import com.example.english_app.dto.request.course.CourseStudentRequest;
import com.example.english_app.dto.request.course.UpdateCourseStudentStatusRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.StudentStatResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.dto.response.course.CourseResponse;
import com.example.english_app.dto.response.course.CourseStudentDetailResponse;
import com.example.english_app.dto.response.course.CourseStudentResponse;
import com.example.english_app.dto.response.course.CourseStudentSummaryResponse;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseStudent;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.CourseMapper;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository.StudentAssignmentSummary;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import com.example.english_app.util.StreakCalculator;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.service.notification.NotificationOutboxService;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CourseStudentService {

    private final CourseStudentRepository courseStudentRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final StudentStatRepository studentStatRepository;
    private final StudentDailyActivityRepository studentDailyActivityRepository;
    private final CourseMapper courseMapper;
    private final CourseAccessService courseAccessService;
    private final PlanAccessService planAccessService;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final NotificationOutboxService notificationOutboxService;
    private final EnrollmentEligibilityService enrollmentEligibilityService;
    private final EnrollmentLifecycleService enrollmentLifecycleService;
    private final CourseProperties courseProperties;

    @Transactional
    public CourseStudentResponse addStudentToCourse(Long actorId, Long courseId, CourseStudentRequest request) {
        Course course = courseRepository.findByIdForUpdate(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireAdmin(actorId);
        if (!Boolean.TRUE.equals(course.getIsActive())) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        Optional<CourseStudent> existingOpt = courseStudentRepository
                .findByCourseIdAndStudentId(courseId, request.getStudentId());
        if (existingOpt.isPresent() && existingOpt.get().getStatus() == CourseStudentStatus.ACTIVE) {
            throw ErrorCode.STUDENT_ALREADY_IN_COURSE.toException();
        }

        User student = userRepository.findById(request.getStudentId())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (student.getRole() != Role.STUDENT || !Boolean.TRUE.equals(student.getIsActive())
                || student.getDeletedAt() != null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        requirePlanFor(course, student.getId());
        enrollmentEligibilityService.requireOpenCourse(course, LocalDate.now(AppTimeZone.ZONE), true);
        enrollmentEligibilityService.requireNotFull(course);

        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        boolean reactivating = existingOpt.isPresent();
        CourseStudent courseStudent = existingOpt.orElseGet(() -> CourseStudent.builder()
                .course(course)
                .student(student)
                .build());
        courseStudent.setStatus(CourseStudentStatus.ACTIVE);
        courseStudent.setJoinedAt(now);

        CourseStudent saved = courseStudentRepository.save(courseStudent);
        String studentKey = reactivating
                ? "course-rejoined:" + saved.getId() + ":" + now.toEpochSecond(ZoneOffset.UTC)
                : "course-joined:" + saved.getId();
        notificationOutboxService.enqueue(student.getId(), NotificationType.SYSTEM, "Bạn đã được thêm vào khóa học",
                "Bạn đã được thêm vào khóa học " + course.getName() + ". Vào khóa học để xem bài tập và tài liệu.",
                studentKey, NotificationOutboxService.target("COURSE", "courseId", course.getId()));
        enrollmentLifecycleService.completePendingOnDirectAdd(courseId, student.getId(), actorId);
        enrollmentLifecycleService.notifyTeacherStudentJoined(course, student, "direct:" + saved.getId());
        cancelPendingIfCourseFull(course, actorId);
        return courseMapper.toCourseStudentResponse(saved);
    }

    @Transactional
    public void removeStudentFromCourse(Long actorId, Long courseId, Long studentId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireAdmin(actorId);
        CourseStudent courseStudent = courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .orElseThrow(() -> ErrorCode.STUDENT_NOT_IN_COURSE.toException());
        courseStudentRepository.delete(courseStudent);
    }

    /** Suspends or re-activates a student's enrollment; INACTIVE students keep their history but lose course access. */
    @Transactional
    public CourseStudentResponse updateStudentStatus(Long actorId, Long courseId, Long studentId,
            UpdateCourseStudentStatusRequest request) {
        boolean activating = request.getStatus() == CourseStudentStatus.ACTIVE;
        Course course = (activating
                ? courseRepository.findByIdForUpdate(courseId)
                : courseRepository.findById(courseId))
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireAdmin(actorId);
        CourseStudent courseStudent = courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .orElseThrow(() -> ErrorCode.STUDENT_NOT_IN_COURSE.toException());
        boolean newlyActivated = activating && courseStudent.getStatus() != CourseStudentStatus.ACTIVE;
        if (newlyActivated) {
            if (!Boolean.TRUE.equals(course.getIsActive())) {
                throw ErrorCode.COURSE_ACCESS_DENIED.toException();
            }
            requirePlanFor(course, studentId);
            enrollmentEligibilityService.requireOpenCourse(course, LocalDate.now(AppTimeZone.ZONE), true);
            enrollmentEligibilityService.requireNotFull(course);
            courseStudent.setJoinedAt(LocalDateTime.now(AppTimeZone.ZONE));
        }
        courseStudent.setStatus(request.getStatus());
        CourseStudent saved = courseStudentRepository.save(courseStudent);
        if (newlyActivated) {
            enrollmentLifecycleService.completePendingOnDirectAdd(courseId, studentId, actorId);
            if (courseStudent.getStudent() != null) {
                enrollmentLifecycleService.notifyTeacherStudentJoined(
                        course, courseStudent.getStudent(), "reactivate:" + saved.getId());
            }
            cancelPendingIfCourseFull(course, actorId);
        }
        return courseMapper.toCourseStudentResponse(saved);
    }

    public PageResponse<CourseStudentDetailResponse> getStudentsByCourseWithStats(Long actorId, Long courseId, String keyword,
            CourseStudentStatus status, Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, course);
        Page<CourseStudent> coursePage = courseStudentRepository.filterStudentsInCourse(courseId, keyword, status,
                pageable);
        List<CourseStudentDetailResponse> content = toDetails(courseId, coursePage.getContent());

        return PageResponse.of(coursePage, content);
    }

    /** Counters of the whole course for the student list's KPI cards; they ignore the list's search and filter. */
    public CourseStudentSummaryResponse summary(Long actorId, Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, course);
        long active = courseStudentRepository.countByCourseIdAndStatus(courseId, CourseStudentStatus.ACTIVE);
        long inactive = courseStudentRepository.countByCourseIdAndStatus(courseId, CourseStudentStatus.INACTIVE);
        List<Double> scores = submissionRepository.averageScoresOfStudentsInCourse(courseId);
        return CourseStudentSummaryResponse.builder()
                .total(active + inactive)
                .active(active)
                .inactive(inactive)
                .averageScore(scores.isEmpty() ? null
                        : Math.round(scores.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 10) / 10.0)
                .gradedStudents(scores.size())
                .build();
    }

    /** One student of the course (any enrollment status) with the same details as the list. */
    public CourseStudentDetailResponse getStudentInCourse(Long actorId, Long courseId, Long studentId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, course);
        CourseStudent enrollment = courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .orElseThrow(() -> ErrorCode.STUDENT_NOT_IN_COURSE.toException());
        return toDetails(courseId, List.of(enrollment)).get(0);
    }

    /** Enrollments with the student's profile, learning stats and assignment results in the course. */
    private List<CourseStudentDetailResponse> toDetails(Long courseId, List<CourseStudent> enrollments) {
        if (enrollments.isEmpty()) {
            return List.of();
        }
        List<Long> studentIds = enrollments.stream().map(cs -> cs.getStudent().getId()).toList();
        long totalAssignments = assignmentRepository.countByCourseId(courseId);
        Map<Long, StudentAssignmentSummary> assignments = submissionRepository
                .summarizeStudentsInCourse(courseId, studentIds)
                .stream()
                .collect(Collectors.toMap(StudentAssignmentSummary::studentId, Function.identity()));
        Map<Long, StudentStat> stats = studentStatRepository
                .findByStudentIdIn(studentIds).stream()
                .collect(Collectors.toMap(StudentStat::getStudentId, Function.identity()));
        Map<Long, Integer> studyMinutes = studentDailyActivityRepository
                .sumTotalStudyMinutesByStudentIdIn(studentIds).stream()
                .collect(Collectors.toMap(
                        StudentDailyActivityRepository.StudentStudyMinutesProjection::getStudentId,
                        p -> p.getTotalStudyMinutes() == null ? 0 : p.getTotalStudyMinutes().intValue()));
        return enrollments.stream().map(cs -> {
            User student = cs.getStudent();
            StudentStat stat = stats.get(student.getId());

            UserResponse userInfo = UserResponse.builder()
                    .id(student.getId())
                    .email(student.getEmail())
                    .phone(student.getPhone())
                    .fullName(student.getFullName())
                    .avatarUrl(student.getAvatarUrl())
                    .isActive(student.getIsActive())
                    .createdAt(student.getCreatedAt())
                    .build();

            StudentStatResponse statInfo = null;
            int totalStudyMinutes = studyMinutes.getOrDefault(student.getId(), 0);
            if (stat != null) {
                statInfo = StudentStatResponse.builder()
                        .totalXp(stat.getTotalXp())
                        .currentStreak(StreakCalculator.activeStreakShort(stat))
                        .longestStreak(stat.getLongestStreak())
                        .streakFreezeCount(stat.getStreakFreezeCount())
                        .lastActivityDate(stat.getLastActivityDate())
                        .totalStudyMinutes(totalStudyMinutes)
                        .updatedAt(stat.getUpdatedAt())
                        .build();
            } else if (totalStudyMinutes > 0) {
                statInfo = StudentStatResponse.builder()
                        .totalXp(0)
                        .currentStreak((short) 0)
                        .longestStreak((short) 0)
                        .streakFreezeCount((short) 0)
                        .totalStudyMinutes(totalStudyMinutes)
                        .build();
            }

            CourseStudentDetailResponse detail = courseMapper.toCourseStudentDetailResponse(cs, userInfo, statInfo);
            StudentAssignmentSummary summary = assignments.get(student.getId());
            detail.setTotalAssignments(totalAssignments);
            detail.setCompletedAssignments(summary == null ? 0 : summary.submitted());
            detail.setAverageScore(summary == null || summary.averageScore() == null ? null
                    : Math.round(summary.averageScore() * 10) / 10.0);
            return detail;
        }).toList();
    }

    public PageResponse<UserResponse> findStudentCandidates(Long actorId, Long courseId, String keyword, Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireAdmin(actorId);
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        PlanName required = course.getRequiredPlan() == null || course.getRequiredPlan() == PlanName.BASIC
                ? PlanName.PREMIUM
                : course.getRequiredPlan();
        Page<User> userPage = userRepository.searchEnrollmentCandidates(normalizedKeyword, Role.STUDENT,
                false, PlanAccessService.plansCovering(required),
                LocalDateTime.now(), courseId, pageable);
        List<UserResponse> content = userPage.getContent().stream()
                .map(student -> UserResponse.builder()
                        .id(student.getId())
                        .email(student.getEmail())
                        .fullName(student.getFullName())
                        .avatarUrl(student.getAvatarUrl())
                        .isActive(student.getIsActive())
                        .build())
                .collect(Collectors.toList());
        return PageResponse.of(userPage, content);
    }

    /**
     * One course of the student, as in their course list: for screens opened straight from a notification or a link.
     * Only a course they are ACTIVE in, that is open and that their plan covers (CourseAccessService.requireActiveStudent).
     */
    public CourseResponse getCourseForStudent(Long studentId, Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireActiveStudent(studentId, course);
        return courseMapper.toCourseResponse(course);
    }

    public PageResponse<CourseResponse> getCoursesByStudent(Long studentId, Pageable pageable) {
        Page<CourseStudent> coursePage = courseStudentRepository.findAllByStudentIdAndStatus(
                studentId, CourseStudentStatus.ACTIVE, pageable);

        List<CourseResponse> content = coursePage.getContent().stream()
                .map(cs -> courseMapper.toCourseResponse(cs.getCourse()))
                .collect(Collectors.toList());

        return PageResponse.of(coursePage, content);
    }

    /** A course is open to its required plan and every higher one. */
    private void requirePlanFor(Course course, Long studentId) {
        PlanName required = course.getRequiredPlan() == null || course.getRequiredPlan() == PlanName.BASIC
                ? PlanName.PREMIUM
                : course.getRequiredPlan();
        if (!planAccessService.canAttend(studentId, required)) {
            throw ErrorCode.STUDENT_PLAN_TOO_LOW.toException();
        }
    }

    private void cancelPendingIfCourseFull(Course course, Long actorId) {
        int maxStudents = course.getMaxStudents() != null
                ? course.getMaxStudents().intValue()
                : courseProperties.getDefaultMaxStudents();
        long activeCount = courseStudentRepository.countByCourseIdAndStatus(course.getId(), CourseStudentStatus.ACTIVE);
        if (activeCount >= maxStudents) {
            enrollmentLifecycleService.waitlistPendingForCourse(
                    course, actorId, EnrollmentLifecycleService.REASON_COURSE_FULL);
        }
    }
}
