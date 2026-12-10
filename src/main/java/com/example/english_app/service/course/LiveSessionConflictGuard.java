package com.example.english_app.service.course;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;

/** Keeps live sessions from overlapping inside one course and across the courses of one teacher. */
@Component
@RequiredArgsConstructor
public class LiveSessionConflictGuard {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final String TEACHER_SCOPE = "live-schedule-teacher";
    private static final String COURSE_SCOPE = "live-schedule-course";

    private final CourseWeekActivityRepository courseWeekActivityRepository;

    /**
     * Serialises schedule writes until the transaction ends, so two requests cannot both pass the overlap check.
     * Keyed by teacher because that check spans all of the teacher's courses; a course without one locks itself.
     */
    public void lockSchedule(Course course) {
        if (course.getTeacher() != null) {
            lockTeacher(course.getTeacher());
        } else {
            courseWeekActivityRepository.lockLiveSchedule(COURSE_SCOPE, course.getId());
        }
    }

    public void lockTeacher(User teacher) {
        courseWeekActivityRepository.lockLiveSchedule(TEACHER_SCOPE, teacher.getId());
    }

    public void requireNoConflict(Course course, Long activityId, LocalDateTime startsAt, LocalDateTime endsAt) {
        if (startsAt == null || endsAt == null) {
            return;
        }
        List<CourseWeekActivity> courseConflicts = courseWeekActivityRepository
                .findConflictingLiveSessionsInCourse(course.getId(), startsAt, endsAt, activityId);
        if (!courseConflicts.isEmpty()) {
            CourseWeekActivity conflict = courseConflicts.get(0);
            throw new AppException(ErrorCode.COURSE_SCHEDULE_CONFLICT,
                    String.format("Khóa học đã có buổi học trực tuyến '%s' (%s) trùng khung giờ này",
                            conflict.getTitle(), timeRange(conflict)));
        }
        if (course.getTeacher() != null) {
            requireTeacherFree(course.getTeacher(), course.getId(), activityId, startsAt, endsAt);
        }
    }

    /** Checks sessions already saved and flushed, so they also see each other through the queries. */
    public void requireNoConflicts(Course course, Collection<CourseWeekActivity> activities) {
        for (CourseWeekActivity activity : activities) {
            if (isScheduledLiveSession(activity)) {
                requireNoConflict(course, activity.getId(), activity.getExactStartsAt(), activity.getExactEndsAt());
            }
        }
    }

    public void requireTeacherCanTakeOver(User teacher, Course course) {
        List<CourseWeekActivity> upcoming = courseWeekActivityRepository
                .findUpcomingLiveSessionsInCourse(course.getId(), AppTimeZone.now());
        for (CourseWeekActivity activity : upcoming) {
            requireTeacherFree(teacher, course.getId(), activity.getId(),
                    activity.getExactStartsAt(), activity.getExactEndsAt());
        }
    }

    private void requireTeacherFree(User teacher, Long courseId, Long activityId,
                                    LocalDateTime startsAt, LocalDateTime endsAt) {
        List<CourseWeekActivity> teacherConflicts = courseWeekActivityRepository
                .findConflictingLiveSessionsForTeacher(teacher.getId(), courseId, startsAt, endsAt, activityId);
        if (teacherConflicts.isEmpty()) {
            return;
        }
        CourseWeekActivity conflict = teacherConflicts.get(0);
        String courseName = conflict.getWeek() != null && conflict.getWeek().getCourse() != null
                ? conflict.getWeek().getCourse().getName()
                : "khóa học khác";
        throw new AppException(ErrorCode.TEACHER_SCHEDULE_CONFLICT,
                String.format("Giáo viên đã có lịch dạy buổi '%s' (Khóa học %s: %s) trùng khung giờ này",
                        conflict.getTitle(), courseName, timeRange(conflict)));
    }

    private static boolean isScheduledLiveSession(CourseWeekActivity activity) {
        return activity.getActivityType() == CourseActivityType.LIVE_SESSION
                && activity.getLiveStatus() != CourseLiveStatus.CANCELLED
                && activity.getExactStartsAt() != null
                && activity.getExactEndsAt() != null;
    }

    private static String timeRange(CourseWeekActivity activity) {
        if (activity.getExactStartsAt() == null || activity.getExactEndsAt() == null) {
            return "";
        }
        return activity.getExactStartsAt().format(TIME_FORMAT) + " - " + activity.getExactEndsAt().format(TIME_FORMAT);
    }
}
