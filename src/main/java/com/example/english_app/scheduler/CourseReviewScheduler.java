package com.example.english_app.scheduler;

import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseReview;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.enums.*;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseReviewRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseReviewStatsService;
import com.example.english_app.service.notification.NotificationOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class CourseReviewScheduler {

    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseReviewRepository courseReviewRepository;
    private final CourseReviewStatsService courseReviewStatsService;
    private final UserRepository userRepository;
    private final NotificationOutboxService notificationOutboxService;

    @Value("${classroom.review.due-days:3}")
    private int dueDays = 3;

    @Scheduled(cron = "${classroom.review.check-cron:0 0 8 * * *}")
    @Transactional
    public void runDailyReviewChecks() {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();

        log.info("Starting daily course review checks at {}", now);

        generatePendingReviews(today);
        handleOverdueReviews(now);
        sendUpcomingReminders(now, today);

        log.info("Finished daily course review checks");
    }

    private void generatePendingReviews(LocalDate today) {
        List<Course> proMaxCourses = courseRepository.findAll().stream()
                .filter(c -> c.getRequiredPlan() == PlanName.PRO_MAX && Boolean.TRUE.equals(c.getIsActive()))
                .toList();

        for (Course course : proMaxCourses) {
            List<CourseStudent> activeStudents = courseStudentRepository
                    .findByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE);
            if (activeStudents.isEmpty()) {
                continue;
            }

            List<CourseWeek> weeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(course.getId());

            // 1. Weekly reviews
            for (CourseWeek week : weeks) {
                if (week.getStatus() != CourseWeekStatus.PUBLISHED) {
                    continue;
                }
                LocalDate weekEnd = week.getStartDate().plusDays(6);
                if (weekEnd.isBefore(today)) {
                    short weekNum = week.getWeekNumber();
                    LocalDateTime dueAt = weekEnd.atTime(23, 59, 59).plusDays(dueDays);

                    for (CourseStudent cs : activeStudents) {
                        User student = cs.getStudent();
                        if (!courseReviewRepository.existsByCourseIdAndStudentIdAndPeriodTypeAndPeriodIndex(
                                course.getId(), student.getId(), CourseReviewPeriodType.WEEK, weekNum)) {

                            Map<String, Object> stats = courseReviewStatsService.aggregatePeriodStats(
                                    course.getId(), student.getId(), week.getStartDate(), weekEnd);

                            CourseReview review = CourseReview.builder()
                                    .course(course)
                                    .student(student)
                                    .periodType(CourseReviewPeriodType.WEEK)
                                    .periodIndex(weekNum)
                                    .periodStart(week.getStartDate())
                                    .periodEnd(weekEnd)
                                    .dueAt(dueAt)
                                    .status(CourseReviewStatus.PENDING)
                                    .statsSnapshot(stats)
                                    .build();
                            courseReviewRepository.save(review);
                        }
                    }

                    // 2. 4-Week Block reviews (end of week 4, 8, 12...)
                    if (weekNum % 4 == 0) {
                        short blockIndex = (short) (weekNum / 4);
                        short startWeekNum = (short) (weekNum - 3);
                        Optional<CourseWeek> startWeekOpt = courseWeekRepository
                                .findByCourseIdAndWeekNumber(course.getId(), startWeekNum);

                        LocalDate blockStart = startWeekOpt.map(CourseWeek::getStartDate)
                                .orElse(week.getStartDate().minusWeeks(3));

                        for (CourseStudent cs : activeStudents) {
                            User student = cs.getStudent();
                            if (!courseReviewRepository.existsByCourseIdAndStudentIdAndPeriodTypeAndPeriodIndex(
                                    course.getId(), student.getId(), CourseReviewPeriodType.BLOCK, blockIndex)) {

                                Map<String, Object> stats = courseReviewStatsService.aggregatePeriodStats(
                                        course.getId(), student.getId(), blockStart, weekEnd);

                                CourseReview review = CourseReview.builder()
                                        .course(course)
                                        .student(student)
                                        .periodType(CourseReviewPeriodType.BLOCK)
                                        .periodIndex(blockIndex)
                                        .periodStart(blockStart)
                                        .periodEnd(weekEnd)
                                        .dueAt(dueAt)
                                        .status(CourseReviewStatus.PENDING)
                                        .statsSnapshot(stats)
                                        .build();
                                courseReviewRepository.save(review);
                            }
                        }
                    }
                }
            }

            // 3. Final review when course ends
            if (course.getStatus() == CourseStatus.ENDED && course.getStartDate() != null && course.getEndDate() != null) {
                LocalDateTime dueAt = course.getEndDate().atTime(23, 59, 59).plusDays(dueDays);

                for (CourseStudent cs : activeStudents) {
                    User student = cs.getStudent();
                    if (!courseReviewRepository.existsByCourseIdAndStudentIdAndPeriodTypeAndPeriodIndex(
                            course.getId(), student.getId(), CourseReviewPeriodType.FINAL, (short) 1)) {

                        Map<String, Object> stats = courseReviewStatsService.aggregatePeriodStats(
                                course.getId(), student.getId(), course.getStartDate(), course.getEndDate());

                        CourseReview review = CourseReview.builder()
                                .course(course)
                                .student(student)
                                .periodType(CourseReviewPeriodType.FINAL)
                                .periodIndex((short) 1)
                                .periodStart(course.getStartDate())
                                .periodEnd(course.getEndDate())
                                .dueAt(dueAt)
                                .status(CourseReviewStatus.PENDING)
                                .statsSnapshot(stats)
                                .build();
                        courseReviewRepository.save(review);
                    }
                }
            }
        }
    }

    private void handleOverdueReviews(LocalDateTime now) {
        List<CourseReview> overdue = courseReviewRepository.findOverdueUnnotifiedReviews(
                List.of(CourseReviewStatus.PENDING, CourseReviewStatus.DRAFT), now);

        List<Long> adminIds = userRepository.findActiveIdsByRole(Role.ADMIN);

        for (CourseReview r : overdue) {
            Course course = r.getCourse();
            User teacher = course.getTeacher();
            User student = r.getStudent();
            String periodName = switch (r.getPeriodType()) {
                case WEEK -> "Tuần " + r.getPeriodIndex();
                case BLOCK -> "Khối " + r.getPeriodIndex();
                case FINAL -> "cuối khóa";
            };

            // Notify teacher
            if (teacher != null) {
                notificationOutboxService.enqueue(
                        teacher.getId(),
                        NotificationType.SYSTEM,
                        "Khẩn cấp: Nhận xét quá hạn",
                        String.format("Nhận xét %s cho học viên %s tại khóa học %s đã quá hạn gửi (%s). Vui lòng gửi sớm nhất có thể.",
                                periodName, student.getFullName(), course.getName(), r.getDueAt().toLocalDate()),
                        "review-overdue-teacher:" + r.getId() + ":" + now.toLocalDate(),
                        NotificationOutboxService.target("COURSE", course.getId().toString())
                );
            }

            // Notify all Admins
            String teacherName = teacher != null ? teacher.getFullName() : "chưa phân công";
            for (Long adminId : adminIds) {
                notificationOutboxService.enqueue(
                        adminId,
                        NotificationType.SYSTEM,
                        "Cảnh báo: Nhận xét Pro Max quá hạn",
                        String.format("Giáo viên %s chưa hoàn thành nhận xét %s cho học viên %s (khóa học %s). Hạn chót là %s.",
                                teacherName, periodName, student.getFullName(), course.getName(), r.getDueAt().toLocalDate()),
                        "review-overdue-admin:" + r.getId() + ":" + adminId + ":" + now.toLocalDate(),
                        NotificationOutboxService.target("COURSE", course.getId().toString())
                );
            }

            r.setOverdueNotifiedAt(now);
            courseReviewRepository.save(r);
        }
    }

    private void sendUpcomingReminders(LocalDateTime now, LocalDate today) {
        // Find pending or draft reviews due within 3 days
        List<CourseReview> allPending = courseReviewRepository.findAllOverdueReviews(
                List.of(CourseReviewStatus.PENDING, CourseReviewStatus.DRAFT), now.plusDays(3));

        // Filter those whose dueAt is still in the future
        List<CourseReview> upcoming = allPending.stream()
                .filter(r -> r.getDueAt().isAfter(now))
                .toList();

        // Group by course teacher
        for (CourseReview r : upcoming) {
            User teacher = r.getCourse().getTeacher();
            if (teacher == null) continue;

            long daysLeft = Math.max(1, java.time.Duration.between(now, r.getDueAt()).toDays());
            String periodName = switch (r.getPeriodType()) {
                case WEEK -> "tuần " + r.getPeriodIndex();
                case BLOCK -> "khối " + r.getPeriodIndex();
                case FINAL -> "cuối khóa";
            };

            notificationOutboxService.enqueue(
                    teacher.getId(),
                    NotificationType.SYSTEM,
                    "Nhắc nhở: Nhận xét định kỳ",
                    String.format("Bạn còn %d ngày để hoàn thành nhận xét %s cho học viên %s tại khóa học %s.",
                            daysLeft, periodName, r.getStudent().getFullName(), r.getCourse().getName()),
                    "review-reminder:" + r.getId() + ":" + today,
                    NotificationOutboxService.target("COURSE", r.getCourse().getId().toString())
            );
        }
    }
}
