package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.dto.response.UserStatsResponse;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.Alert;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.Content;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.Courses;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.EnrollmentRequests;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.Learners;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.PlacementMatrix;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse.TeacherWorkload;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.AdminAlertCode;
import com.example.english_app.entity.enums.AlertSeverity;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.repository.admin.AdminDashboardStore;
import com.example.english_app.repository.admin.AdminDashboardStore.ActiveLearners;
import com.example.english_app.repository.admin.AdminDashboardStore.ContentCounts;
import com.example.english_app.repository.admin.AdminDashboardStore.CourseStatusCount;
import com.example.english_app.repository.admin.AdminDashboardStore.QuestionCell;
import com.example.english_app.repository.admin.AdminDashboardStore.Sample;
import com.example.english_app.service.subscription.AdminSubscriptionService;
import com.example.english_app.service.user.AdminUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private final AdminDashboardStore store;
    private final AdminUserService adminUserService;
    private final AdminSubscriptionService adminSubscriptionService;
    private final AdminDashboardProperties properties;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AdminDashboardOverviewResponse overview() {
        LocalDateTime now = LocalDateTime.now(clock);
        int sampleSize = Math.max(1, properties.getAlertSampleSize());
        ActiveLearners active = store.activeLearners(now.toLocalDate());
        Sample lowScoring = store.lowScoringExercises(
                now.toLocalDate().minusDays(properties.getStatsDefaultDays() - 1L).atStartOfDay(), now,
                Math.max(1, properties.getMinExerciseAttempts()), properties.getLowExerciseScore(), sampleSize);

        UserStatsResponse users = adminUserService.getStats();
        AdminSubscriptionSummaryResponse subscriptions = adminSubscriptionService.summary();
        Courses courses = courses();
        ContentCounts counts = store.contentCounts();
        PlacementMatrix matrix = placementMatrix(store.activeQuestionCells());
        int overdueHours = properties.getEnrollmentOverdueHours();
        EnrollmentRequests enrollments = new EnrollmentRequests(
                store.pendingEnrollmentRequests(), store.overdueEnrollmentRequests(overdueHours), overdueHours);

        List<Alert> alerts = alerts(
                store.openCoursesWithUnavailableTeacher(sampleSize),
                store.openCoursesWithoutSchedule(sampleSize),
                enrollments, store.subscriptionsWithPaymentIssue(), subscriptions, matrix, counts,
                store.stuckJobs(now.minusMinutes(properties.getStuckJobMinutes())),
                lowScoring, properties.getLowExerciseScore(), properties.getStatsDefaultDays());

        return new AdminDashboardOverviewResponse(now, users,
                new Learners(active.day(), active.week(), active.month()), courses, subscriptions,
                content(counts, matrix), enrollments, alerts);
    }

    private Courses courses() {
        long total = 0;
        long open = 0;
        Map<CourseStatus, Long> activeByStatus = new EnumMap<>(CourseStatus.class);
        for (CourseStatus status : CourseStatus.values()) {
            activeByStatus.put(status, 0L);
        }
        for (CourseStatusCount row : store.courseStatusCounts()) {
            total += row.total();
            if (row.active()) {
                activeByStatus.merge(row.status(), row.total(), Long::sum);
                if (row.status() != CourseStatus.ENDED) {
                    open += row.total();
                }
            }
        }
        long active = activeByStatus.values().stream().mapToLong(Long::longValue).sum();
        List<TeacherWorkload> workloads = store.teacherWorkloads(properties.getTopTeachers()).stream()
                .map(w -> new TeacherWorkload(w.teacherId(), w.fullName(), w.openCourses(), w.totalCourses(),
                        w.activeStudents()))
                .toList();
        return new Courses(total, active, open, activeByStatus, workloads);
    }

    PlacementMatrix placementMatrix(List<QuestionCell> cells) {
        int threshold = properties.getSparseQuestionCell();
        int slots = CefrLevel.values().length * Skill.values().length;
        long filled = cells.stream().filter(cell -> cell.active() > 0).count();
        int sparse = (int) cells.stream().filter(cell -> cell.active() > 0 && cell.active() < threshold).count();
        long questions = cells.stream().mapToLong(QuestionCell::active).sum();
        return new PlacementMatrix(slots, (int) Math.max(0, slots - filled), sparse, threshold, questions);
    }

    private static Content content(ContentCounts c, PlacementMatrix matrix) {
        return new Content(c.vocabularyTotal(), c.vocabularyPublished(), c.topicsActive(), c.topicsWithoutWords(),
                c.exercisesDraft(), c.exercisesPublished(), c.speakingTotal(), c.speakingActive(), c.ipaPhonemes(),
                c.announcements(), matrix);
    }

    static List<Alert> alerts(Sample teacherUnavailable, Sample unscheduled, EnrollmentRequests enrollments,
                              long paymentIssues, AdminSubscriptionSummaryResponse subscriptions,
                              PlacementMatrix matrix, ContentCounts content, long stuckJobs,
                              Sample lowScoring, int lowScoreThreshold, int lowScoreDays) {
        List<Alert> alerts = new ArrayList<>();
        if (stuckJobs > 0) {
            alerts.add(new Alert(AdminAlertCode.BACKGROUND_JOBS_STUCK, AlertSeverity.CRITICAL, stuckJobs,
                    stuckJobs + " việc chạy nền bị kẹt (lộ trình, thông báo, xóa tài khoản…)", List.of()));
        }
        if (teacherUnavailable.total() > 0) {
            alerts.add(new Alert(AdminAlertCode.COURSE_TEACHER_UNAVAILABLE, AlertSeverity.CRITICAL,
                    teacherUnavailable.total(),
                    teacherUnavailable.total() + " khóa học đang mở có giáo viên bị khóa hoặc đã xóa tài khoản",
                    teacherUnavailable.names()));
        }
        if (paymentIssues > 0) {
            alerts.add(new Alert(AdminAlertCode.SUBSCRIPTION_PAYMENT_ISSUE, AlertSeverity.WARNING, paymentIssues,
                    paymentIssues + " thuê bao Google Play gia hạn không thành công", List.of()));
        }
        if (enrollments.overdue() > 0) {
            alerts.add(new Alert(AdminAlertCode.ENROLLMENT_REQUESTS_OVERDUE, AlertSeverity.WARNING,
                    enrollments.overdue(), enrollments.overdue() + " yêu cầu vào khóa học chờ duyệt quá "
                    + enrollments.overdueHours() + " giờ", List.of()));
        }
        if (subscriptions.endingSoon() > 0) {
            alerts.add(new Alert(AdminAlertCode.SUBSCRIPTIONS_ENDING_SOON, AlertSeverity.WARNING,
                    subscriptions.endingSoon(), subscriptions.endingSoon() + " thuê bao trả phí hết hạn trong "
                    + subscriptions.endingSoonDays() + " ngày tới", List.of()));
        }
        if (matrix.emptyCells() > 0) {
            alerts.add(new Alert(AdminAlertCode.PLACEMENT_MATRIX_GAPS, AlertSeverity.WARNING, matrix.emptyCells(),
                    matrix.emptyCells() + " ô CEFR × kỹ năng của bài kiểm tra đầu vào chưa có câu hỏi", List.of()));
        } else if (matrix.sparseCells() > 0) {
            alerts.add(new Alert(AdminAlertCode.PLACEMENT_MATRIX_GAPS, AlertSeverity.INFO, matrix.sparseCells(),
                    matrix.sparseCells() + " ô CEFR × kỹ năng của bài kiểm tra đầu vào có dưới "
                    + matrix.sparseThreshold() + " câu hỏi", List.of()));
        }
        if (lowScoring.total() > 0) {
            alerts.add(new Alert(AdminAlertCode.EXERCISES_LOW_SCORE, AlertSeverity.WARNING, lowScoring.total(),
                    lowScoring.total() + " bài luyện kỹ năng có điểm trung bình dưới " + lowScoreThreshold
                    + " trong " + lowScoreDays + " ngày qua: nên rà soát đề và đáp án", lowScoring.names()));
        }
        if (unscheduled.total() > 0) {
            alerts.add(new Alert(AdminAlertCode.COURSE_UNSCHEDULED, AlertSeverity.INFO, unscheduled.total(),
                    unscheduled.total() + " khóa học đang mở chưa có ngày khai giảng hoặc ngày kết thúc",
                    unscheduled.names()));
        }
        if (content.topicsWithoutWords() > 0) {
            alerts.add(new Alert(AdminAlertCode.TOPICS_WITHOUT_WORDS, AlertSeverity.INFO, content.topicsWithoutWords(),
                    content.topicsWithoutWords() + " chủ đề đang mở chưa có từ vựng đã xuất bản", List.of()));
        }
        if (content.exercisesDraft() > 0) {
            alerts.add(new Alert(AdminAlertCode.EXERCISES_IN_DRAFT, AlertSeverity.INFO, content.exercisesDraft(),
                    content.exercisesDraft() + " bài luyện kỹ năng đang là bản nháp", List.of()));
        }
        alerts.sort(Comparator.comparing(Alert::severity));
        return alerts;
    }
}
