package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PlanAccessService;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Coordinates enrollment side effects across courses, subscriptions, and notifications while keeping
 * bean dependencies acyclic.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnrollmentLifecycleService {

    public static final String REASON_COURSE_FULL = "Khóa học đã đủ học viên";
    public static final String REASON_PLAN_LOST = "Gói tài khoản hiện tại không còn đủ điều kiện tham gia khóa học này";
    public static final String REASON_COURSE_CLOSED = "Khóa học đã đóng đăng ký hoặc kết thúc";

    private final EnrollmentRequestRepository enrollmentRequestRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final PlanAccessService planAccessService;
    private final NotificationOutboxService notificationOutboxService;
    private final ClassroomProperties classroomProperties;
    private final EnrollmentEligibilityService eligibilityService;

    @Transactional
    public void notifyNewPendingRequestToAdmins(Course course, EnrollmentRequest request) {
        if (course == null || request == null || request.getStudent() == null) {
            return;
        }
        List<Long> adminIds = userRepository.findActiveIdsByRole(Role.ADMIN);
        if (adminIds.isEmpty()) {
            return;
        }
        long pendingCount = enrollmentRequestRepository.countByCourseIdAndStatus(
                course.getId(), EnrollmentRequestStatus.PENDING);
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        ObjectNode target = NotificationOutboxService.target("ENROLLMENT_REQUESTS", "courseId", course.getId());

        String title;
        String body;
        String keyPrefix;
        if (pendingCount <= 1) {
            title = "Có yêu cầu vào khóa học mới";
            body = "Học viên " + request.getStudent().getFullName()
                    + " vừa gửi yêu cầu tham gia khóa học " + course.getName() + ".";
            keyPrefix = "enrollment-new:req:" + request.getId();
        } else {
            title = "Khóa học " + course.getName() + " có yêu cầu tham gia mới";
            body = "Khóa học " + course.getName() + " hiện có " + pendingCount + " yêu cầu tham gia đang chờ duyệt.";
            keyPrefix = "enrollment-new-batch:" + course.getId() + ":" + today;
        }

        for (Long adminId : adminIds) {
            notificationOutboxService.enqueue(
                    adminId,
                    NotificationType.SYSTEM,
                    title,
                    body,
                    keyPrefix + ":admin:" + adminId,
                    target);
        }
    }

    @Transactional
    public void notifyTeacherStudentJoined(Course course, User student, String keySuffix) {
        if (course == null || course.getTeacher() == null || student == null) {
            return;
        }
        Long teacherId = course.getTeacher().getId();
        if (teacherId == null || teacherId.equals(student.getId())) {
            return;
        }
        notificationOutboxService.enqueue(
                teacherId,
                NotificationType.SYSTEM,
                "Khóa học có học viên mới",
                "Học viên " + student.getFullName() + " vừa tham gia khóa học " + course.getName() + ".",
                "course-student-joined:" + course.getId() + ":" + student.getId() + ":" + keySuffix,
                NotificationOutboxService.target("COURSE", "courseId", course.getId()));
    }

    @Transactional
    public void notifyAdminsPlanActivated(User user, PlanName plan, String eventKey) {
        if (user == null || user.getId() == null || user.getRole() != Role.STUDENT
                || user.getDeletedAt() != null || !Boolean.TRUE.equals(user.getIsActive())
                || plan == null || plan == PlanName.BASIC) {
            return;
        }
        List<Long> adminIds = userRepository.findActiveIdsByRole(Role.ADMIN);
        if (adminIds.isEmpty()) {
            return;
        }
        String planLabel = plan == PlanName.PRO_MAX ? "Pro Max" : "Premium";
        ObjectNode target = NotificationOutboxService.target("COURSE_SUGGESTIONS", "studentId", user.getId());
        String title = "Học viên vừa kích hoạt gói " + planLabel;
        String body = "Học viên " + user.getFullName() + " (" + user.getEmail()
                + ") vừa kích hoạt gói " + planLabel + ". Nhấn để xem các khóa học gợi ý phù hợp.";
        for (Long adminId : adminIds) {
            notificationOutboxService.enqueue(
                    adminId,
                    NotificationType.SYSTEM,
                    title,
                    body,
                    "plan-activated-admin:" + eventKey + ":user:" + user.getId() + ":admin:" + adminId,
                    target);
        }
    }

    @Transactional
    public void completePendingOnDirectAdd(Long courseId, Long studentId, Long actorId) {
        enrollmentRequestRepository
                .findByCourseIdAndStudentIdAndStatus(courseId, studentId, EnrollmentRequestStatus.PENDING)
                .ifPresent(req -> {
                    User actor = actorId == null ? null : userRepository.findById(actorId).orElse(null);
                    req.setStatus(EnrollmentRequestStatus.APPROVED);
                    req.setDecidedBy(actor);
                    req.setDecisionNote("Được quản trị viên thêm trực tiếp vào khóa học");
                    req.setDecidedAt(LocalDateTime.now(AppTimeZone.ZONE));
                    enrollmentRequestRepository.save(req);
                });
    }

    @Transactional
    public int waitlistPendingForCourse(Course course, Long decidedById, String reason) {
        if (course == null || course.getId() == null) {
            return 0;
        }
        List<EnrollmentRequest> pending = enrollmentRequestRepository
                .findByCourseIdAndStatusOrderByCreatedAtAsc(course.getId(), EnrollmentRequestStatus.PENDING);
        if (pending.isEmpty()) {
            return 0;
        }
        User decider = decidedById == null ? null : userRepository.findById(decidedById).orElse(null);
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        for (EnrollmentRequest req : pending) {
            req.setStatus(EnrollmentRequestStatus.WAITLISTED);
            req.setDecisionNote(reason);
            req.setDecidedBy(decider);
            req.setDecidedAt(now);
        }
        enrollmentRequestRepository.saveAll(pending);
        for (EnrollmentRequest req : pending) {
            notifyStudentWaitlisted(req, course, reason);
        }
        return pending.size();
    }

    private void notifyStudentWaitlisted(EnrollmentRequest req, Course course, String reason) {
        notificationOutboxService.enqueue(
                req.getStudent().getId(),
                NotificationType.SYSTEM,
                "Yêu cầu vào khóa học được chuyển vào danh sách chờ",
                "Khóa học " + course.getName() + " hiện đã đủ học viên. Yêu cầu của bạn đã được chuyển vào danh sách chờ (Waitlist) thay vì hủy.",
                "enrollment-waitlisted:" + req.getId(),
                NotificationOutboxService.target("AVAILABLE_COURSES", "courseId", course.getId()));
    }

    @Transactional
    public int cancelPendingForCourse(Course course, Long decidedById, String reason) {
        if (course == null || course.getId() == null) {
            return 0;
        }
        List<EnrollmentRequest> pending = enrollmentRequestRepository
                .findByCourseIdAndStatusOrderByCreatedAtAsc(course.getId(), EnrollmentRequestStatus.PENDING);
        if (pending.isEmpty()) {
            return 0;
        }
        User decider = decidedById == null ? null : userRepository.findById(decidedById).orElse(null);
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        for (EnrollmentRequest req : pending) {
            req.setStatus(EnrollmentRequestStatus.CANCELLED);
            req.setDecisionNote(reason);
            req.setDecidedBy(decider);
            req.setDecidedAt(now);
        }
        enrollmentRequestRepository.saveAll(pending);
        for (EnrollmentRequest req : pending) {
            notifyStudentAutoCancelled(req, course, reason);
        }
        return pending.size();
    }

    @Transactional
    public int cancelIneligiblePendingForStudent(Long studentId) {
        List<EnrollmentRequest> pending = enrollmentRequestRepository
                .findByStudentIdAndStatusIn(studentId, List.of(EnrollmentRequestStatus.PENDING, EnrollmentRequestStatus.WAITLISTED));
        if (pending.isEmpty()) {
            return 0;
        }
        PlanName currentPlan = planAccessService.currentPlan(studentId);
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        List<EnrollmentRequest> toCancel = new ArrayList<>();
        for (EnrollmentRequest req : pending) {
            PlanName required = eligibilityService.normalizeRequiredPlan(req.getCourse().getRequiredPlan());
            if (!currentPlan.covers(required)) {
                req.setStatus(EnrollmentRequestStatus.CANCELLED);
                req.setDecisionNote(REASON_PLAN_LOST);
                req.setDecidedAt(now);
                toCancel.add(req);
            }
        }
        if (toCancel.isEmpty()) {
            return 0;
        }
        enrollmentRequestRepository.saveAll(toCancel);
        for (EnrollmentRequest req : toCancel) {
            notifyStudentAutoCancelled(req, req.getCourse(), REASON_PLAN_LOST);
        }
        log.info("Auto-cancelled {} ineligible pending/waitlisted enrollment request(s) for student {}", toCancel.size(), studentId);
        return toCancel.size();
    }

    @Transactional
    public int cancelPendingForClosedCourses(LocalDate today) {
        List<EnrollmentRequest> pending = enrollmentRequestRepository.findAllPendingDetailed();
        if (pending.isEmpty()) {
            return 0;
        }
        Map<Long, Long> activeCounts = loadActiveCounts(pending);
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        List<EnrollmentRequest> toCancel = new ArrayList<>();
        List<EnrollmentRequest> toWaitlist = new ArrayList<>();
        for (EnrollmentRequest req : pending) {
            Course course = req.getCourse();
            String reason = closureOrCapacityReason(course, activeCounts, today);
            if (REASON_COURSE_FULL.equals(reason)) {
                req.setStatus(EnrollmentRequestStatus.WAITLISTED);
                req.setDecisionNote(reason);
                req.setDecidedAt(now);
                toWaitlist.add(req);
            } else if (reason != null) {
                req.setStatus(EnrollmentRequestStatus.CANCELLED);
                req.setDecisionNote(reason);
                req.setDecidedAt(now);
                toCancel.add(req);
            }
        }
        if (!toWaitlist.isEmpty()) {
            enrollmentRequestRepository.saveAll(toWaitlist);
            for (EnrollmentRequest req : toWaitlist) {
                notifyStudentWaitlisted(req, req.getCourse(), req.getDecisionNote());
            }
        }
        if (!toCancel.isEmpty()) {
            enrollmentRequestRepository.saveAll(toCancel);
            for (EnrollmentRequest req : toCancel) {
                notifyStudentAutoCancelled(req, req.getCourse(), req.getDecisionNote());
            }
        }
        log.info("Handled {} closed/full request(s): {} waitlisted, {} cancelled",
                toWaitlist.size() + toCancel.size(), toWaitlist.size(), toCancel.size());
        return toCancel.size() + toWaitlist.size();
    }

    @Transactional
    public int runDailyCleanup() {
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        List<EnrollmentRequest> pending = enrollmentRequestRepository.findAllPendingDetailed();
        if (pending.isEmpty()) {
            return 0;
        }
        Map<Long, Long> activeCounts = loadActiveCounts(pending);
        Set<Long> studentIds = new HashSet<>();
        for (EnrollmentRequest req : pending) {
            studentIds.add(req.getStudent().getId());
        }
        Map<Long, PlanName> currentPlans = planAccessService.currentPlans(studentIds);
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);

        List<EnrollmentRequest> toCancel = new ArrayList<>();
        List<EnrollmentRequest> toWaitlist = new ArrayList<>();
        for (EnrollmentRequest req : pending) {
            Course course = req.getCourse();
            User student = req.getStudent();
            String reason = closureOrCapacityReason(course, activeCounts, today);
            if (reason == null) {
                PlanName currentPlan = currentPlans.getOrDefault(student.getId(), PlanName.BASIC);
                PlanName required = eligibilityService.normalizeRequiredPlan(course.getRequiredPlan());
                if (!Boolean.TRUE.equals(student.getIsActive()) || student.getDeletedAt() != null
                        || !currentPlan.covers(required)) {
                    reason = REASON_PLAN_LOST;
                }
            }
            if (REASON_COURSE_FULL.equals(reason)) {
                req.setStatus(EnrollmentRequestStatus.WAITLISTED);
                req.setDecisionNote(reason);
                req.setDecidedAt(now);
                toWaitlist.add(req);
            } else if (reason != null) {
                req.setStatus(EnrollmentRequestStatus.CANCELLED);
                req.setDecisionNote(reason);
                req.setDecidedAt(now);
                toCancel.add(req);
            }
        }
        if (!toWaitlist.isEmpty()) {
            enrollmentRequestRepository.saveAll(toWaitlist);
            for (EnrollmentRequest req : toWaitlist) {
                notifyStudentWaitlisted(req, req.getCourse(), req.getDecisionNote());
            }
        }
        if (!toCancel.isEmpty()) {
            enrollmentRequestRepository.saveAll(toCancel);
            for (EnrollmentRequest req : toCancel) {
                notifyStudentAutoCancelled(req, req.getCourse(), req.getDecisionNote());
            }
        }
        log.info("Daily enrollment cleanup processed {} request(s): {} waitlisted, {} cancelled",
                toWaitlist.size() + toCancel.size(), toWaitlist.size(), toCancel.size());
        return toCancel.size() + toWaitlist.size();
    }

    @Transactional
    public int remindStalePendingRequests() {
        Duration remindAfter = classroomProperties.getEnrollment().getRemindAfter();
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        List<EnrollmentRequest> stale = enrollmentRequestRepository.findPendingOlderThan(now.minus(remindAfter));
        if (stale.isEmpty()) {
            return 0;
        }
        List<Long> adminIds = userRepository.findActiveIdsByRole(Role.ADMIN);
        if (adminIds.isEmpty()) {
            return 0;
        }
        Map<Long, List<EnrollmentRequest>> byCourse = new LinkedHashMap<>();
        for (EnrollmentRequest req : stale) {
            byCourse.computeIfAbsent(req.getCourse().getId(), ignored -> new ArrayList<>()).add(req);
        }
        LocalDate today = now.toLocalDate();
        long days = Math.max(1, remindAfter.toDays());
        for (Map.Entry<Long, List<EnrollmentRequest>> entry : byCourse.entrySet()) {
            Long courseId = entry.getKey();
            List<EnrollmentRequest> reqs = entry.getValue();
            Course course = reqs.get(0).getCourse();
            String title = "Nhắc duyệt yêu cầu vào khóa học " + course.getName();
            String body = "Khóa học " + course.getName() + " đang có " + reqs.size()
                    + " yêu cầu tham gia chờ duyệt quá " + days + " ngày.";
            ObjectNode target = NotificationOutboxService.target("ENROLLMENT_REQUESTS", "courseId", courseId);
            for (Long adminId : adminIds) {
                notificationOutboxService.enqueue(
                        adminId,
                        NotificationType.SYSTEM,
                        title,
                        body,
                        "enrollment-remind:" + courseId + ":" + today + ":admin:" + adminId,
                        target);
            }
        }
        return byCourse.size();
    }

    private void notifyStudentAutoCancelled(EnrollmentRequest req, Course course, String reason) {
        notificationOutboxService.enqueue(
                req.getStudent().getId(),
                NotificationType.SYSTEM,
                "Yêu cầu tham gia khóa học đã được hủy",
                "Yêu cầu tham gia khóa học " + course.getName() + " đã tự động hủy. Lý do: " + reason + ".",
                "enrollment-cancelled:" + req.getId(),
                NotificationOutboxService.target("AVAILABLE_COURSES", "courseId", course.getId()));
    }

    private Map<Long, Long> loadActiveCounts(List<EnrollmentRequest> pending) {
        Set<Long> courseIds = new HashSet<>();
        for (EnrollmentRequest req : pending) {
            courseIds.add(req.getCourse().getId());
        }
        Map<Long, Long> map = new LinkedHashMap<>();
        if (!courseIds.isEmpty()) {
            for (CourseStudentRepository.CourseCount count : courseStudentRepository.countActiveByCourseIds(courseIds)) {
                map.put(count.courseId(), count.total());
            }
        }
        return map;
    }

    private String closureOrCapacityReason(Course course, Map<Long, Long> activeCounts, LocalDate today) {
        if (!eligibilityService.isCourseOpenForEnrollment(course, today, false)) {
            return REASON_COURSE_CLOSED;
        }
        int maxStudents = eligibilityService.effectiveMaxStudents(course);
        long activeCount = activeCounts.getOrDefault(course.getId(), 0L);
        if (activeCount >= maxStudents) {
            return REASON_COURSE_FULL;
        }
        return null;
    }
}

