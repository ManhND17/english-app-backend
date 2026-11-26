package com.example.english_app.service.classroom;

import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Centralizes course enrollment conditions 1-8 and CEFR/deadline matching rules (weekly_course_design §6.4).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EnrollmentEligibilityService {

    private final CourseStudentRepository courseStudentRepository;
    private final EnrollmentRequestRepository enrollmentRequestRepository;
    private final PlanAccessService planAccessService;
    private final LearnerProfileRepository learnerProfileRepository;
    private final OnboardingRepository onboardingRepository;
    private final ClassroomProperties classroomProperties;

    public CefrLevel resolveStudentCefr(Long studentId) {
        return learnerProfileRepository.findById(studentId)
                .map(LearnerProfile::getCefrLevel)
                .or(() -> onboardingRepository.findByStudentId(studentId)
                        .map(StudentOnboarding::getPlacementCefrLevel))
                .orElse(null);
    }

    public Map<Long, CefrLevel> resolveStudentCefrs(Collection<Long> studentIds) {
        Map<Long, CefrLevel> result = new HashMap<>();
        if (studentIds == null || studentIds.isEmpty()) {
            return result;
        }
        learnerProfileRepository.findAllById(studentIds).forEach(profile -> {
            if (profile.getCefrLevel() != null) {
                result.put(profile.getStudentId(), profile.getCefrLevel());
            }
        });
        for (Long studentId : studentIds) {
            if (!result.containsKey(studentId)) {
                onboardingRepository.findByStudentId(studentId)
                        .map(StudentOnboarding::getPlacementCefrLevel)
                        .ifPresent(level -> result.put(studentId, level));
            }
        }
        return result;
    }

    public PlanName normalizeRequiredPlan(PlanName required) {
        return required == null || required == PlanName.BASIC ? PlanName.PREMIUM : required;
    }

    public int effectiveMaxStudents(Course course) {
        return course.getMaxStudents() != null
                ? course.getMaxStudents().intValue()
                : classroomProperties.getDefaultMaxStudents();
    }

    public boolean matchesCefrRange(CefrLevel studentCefr, CefrLevel courseCefr) {
        if (studentCefr == null || courseCefr == null) {
            return true;
        }
        return Math.abs(courseCefr.ordinal() - studentCefr.ordinal()) <= 1;
    }

    public boolean isWithinEnrollmentDeadline(Course course, LocalDate today) {
        if (course.getEndDate() != null && today.isAfter(course.getEndDate())) {
            return false;
        }
        if (course.getEnrollmentOpenAt() != null && today.isBefore(course.getEnrollmentOpenAt())) {
            return false;
        }
        if (course.getEnrollmentCloseAt() != null) {
            return !today.isAfter(course.getEnrollmentCloseAt());
        }
        if (course.getStatus() == CourseStatus.IN_PROGRESS) {
            Short currentWeek = course.weekOn(today);
            int maxLateWeeks = classroomProperties.getEnrollment().getLateJoinWeeks();
            return currentWeek == null || currentWeek <= maxLateWeeks;
        }
        return true;
    }

    public boolean isCourseOpenForEnrollment(Course course, LocalDate today, boolean allowDraft) {
        if (!Boolean.TRUE.equals(course.getIsActive())) {
            return false;
        }
        CourseStatus status = course.getStatus();
        boolean statusOk = status == CourseStatus.ENROLLING
                || status == CourseStatus.IN_PROGRESS
                || (allowDraft && status == CourseStatus.DRAFT);
        if (!statusOk) {
            return false;
        }
        return isWithinEnrollmentDeadline(course, today);
    }

    public void requireActiveStudentAccount(User student) {
        if (student == null
                || student.getRole() != Role.STUDENT
                || !Boolean.TRUE.equals(student.getIsActive())
                || student.getDeletedAt() != null) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
    }

    public void requireEligiblePlan(Long studentId, Course course) {
        PlanName required = normalizeRequiredPlan(course.getRequiredPlan());
        if (!planAccessService.canAttend(studentId, required)) {
            throw new AppException(ErrorCode.COURSE_PLAN_REQUIRED, new LimitDetails(LimitType.COURSE_PLAN,
                    planAccessService.currentPlan(studentId), null, null, null, required));
        }
    }

    public void requireOpenCourse(Course course, LocalDate today, boolean allowDraft) {
        if (!isCourseOpenForEnrollment(course, today, allowDraft)) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
    }

    public void requireNotFull(Course course) {
        long activeCount = courseStudentRepository.countByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE);
        if (activeCount >= effectiveMaxStudents(course)) {
            throw ErrorCode.COURSE_FULL.toException();
        }
    }

    public void requireNotAlreadyActiveEnrolled(Long courseId, Long studentId) {
        courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .filter(cs -> cs.getStatus() == ClassStudentStatus.ACTIVE)
                .ifPresent(cs -> {
                    throw ErrorCode.ALREADY_ENROLLED.toException();
                });
    }

    public void requireEligibleForApproval(User student, Course course, LocalDate today) {
        requireActiveStudentAccount(student);
        requireEligiblePlan(student.getId(), course);
        requireOpenCourse(course, today, false);
        requireNotFull(course);
        requireNotAlreadyActiveEnrolled(course.getId(), student.getId());
    }

    /** Facts about one student/course pair that decide whether a new enrollment request may be created. */
    public record EnrollmentFacts(boolean planEligible, long activeCount, boolean alreadyActive,
                                  boolean hasOpenRequest, long openRequestCount) {
    }

    /** Outcome of {@link #evaluate}: {@code blocker} is the error a POST would raise, or null when allowed. */
    public record EnrollmentVerdict(ErrorCode blocker) {
        public static final EnrollmentVerdict ALLOWED = new EnrollmentVerdict(null);

        public boolean canRequest() {
            return blocker == null;
        }
    }

    /**
     * Single source of truth for "may this student request this course now?". The POST endpoint throws
     * {@link EnrollmentVerdict#blocker()}; the available/catalog listings derive {@code canRequest} and the CTA from it,
     * so the button can never disagree with what the POST accepts. Checks run in the order of the codes returned.
     */
    public EnrollmentVerdict evaluate(Course course, LocalDate today, EnrollmentFacts facts) {
        if (!facts.planEligible()) {
            return new EnrollmentVerdict(ErrorCode.COURSE_PLAN_REQUIRED);
        }
        if (!isCourseOpenForEnrollment(course, today, false)) {
            return new EnrollmentVerdict(ErrorCode.COURSE_CLOSED);
        }
        if (facts.activeCount() >= effectiveMaxStudents(course)) {
            return new EnrollmentVerdict(ErrorCode.COURSE_FULL);
        }
        if (facts.alreadyActive()) {
            return new EnrollmentVerdict(ErrorCode.ALREADY_ENROLLED);
        }
        if (facts.hasOpenRequest()) {
            return new EnrollmentVerdict(ErrorCode.ENROLLMENT_REQUEST_EXISTS);
        }
        if (facts.openRequestCount() >= classroomProperties.getEnrollment().getMaxPending()) {
            return new EnrollmentVerdict(ErrorCode.TOO_MANY_ENROLLMENT_REQUESTS);
        }
        return EnrollmentVerdict.ALLOWED;
    }

    public void requireEligibleForRequest(User student, Course course, LocalDate today) {
        requireActiveStudentAccount(student);
        List<EnrollmentRequestStatus> open = List.of(EnrollmentRequestStatus.PENDING, EnrollmentRequestStatus.WAITLISTED);
        EnrollmentFacts facts = new EnrollmentFacts(
                planAccessService.canAttend(student.getId(), normalizeRequiredPlan(course.getRequiredPlan())),
                courseStudentRepository.countByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE),
                courseStudentRepository.findByCourseIdAndStudentId(course.getId(), student.getId())
                        .filter(cs -> cs.getStatus() == ClassStudentStatus.ACTIVE).isPresent(),
                enrollmentRequestRepository.existsByCourseIdAndStudentIdAndStatusIn(course.getId(), student.getId(), open),
                enrollmentRequestRepository.countByStudentIdAndStatusIn(student.getId(), open));
        EnrollmentVerdict verdict = evaluate(course, today, facts);
        if (!verdict.canRequest()) {
            throw verdict.blocker().toException();
        }
    }

    public long countOpenRequests(Long studentId) {
        return enrollmentRequestRepository.countByStudentIdAndStatusIn(
                studentId, List.of(EnrollmentRequestStatus.PENDING, EnrollmentRequestStatus.WAITLISTED));
    }

    /** Active head-count per course in one query. */
    public Map<Long, Long> loadActiveCounts(Collection<Long> courseIds) {
        Map<Long, Long> counts = new HashMap<>();
        if (!courseIds.isEmpty()) {
            for (CourseStudentRepository.CourseCount row : courseStudentRepository.countActiveByCourseIds(courseIds)) {
                counts.put(row.courseId(), row.total());
            }
        }
        return counts;
    }

    /** The request that matters most per course for this student: an open one (PENDING/WAITLISTED) wins, else the newest. */
    public Map<Long, EnrollmentRequest> relevantRequestsByCourse(Long studentId, Collection<Long> courseIds) {
        Map<Long, EnrollmentRequest> result = new HashMap<>();
        if (courseIds.isEmpty()) {
            return result;
        }
        for (EnrollmentRequest req : enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(studentId, courseIds)) {
            result.merge(req.getCourse().getId(), req, (existing, incoming) -> {
                if (isOpen(existing.getStatus())) {
                    return existing;
                }
                return isOpen(incoming.getStatus()) ? incoming : existing;
            });
        }
        return result;
    }

    public static boolean isOpen(EnrollmentRequestStatus status) {
        return status == EnrollmentRequestStatus.PENDING || status == EnrollmentRequestStatus.WAITLISTED;
    }
}
