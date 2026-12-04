package com.example.english_app.service.course;

import com.example.english_app.dto.request.course.ApplyLiveScheduleRequest;
import com.example.english_app.dto.request.course.UpdateLiveAttendanceRequest;
import com.example.english_app.dto.response.course.*;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.entity.course.*;
import com.example.english_app.entity.enums.*;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.course.*;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseLiveScheduleService {

    private final CourseRepository courseRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final CourseLiveAttendanceRepository courseLiveAttendanceRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final CourseAccessService courseAccessService;
    private final CourseWeekService courseWeekService;
    private final CourseActivityService courseActivityService;
    private final StudentDailyActivityRepository studentDailyActivityRepository;
    private final LiveSessionConflictGuard liveSessionConflictGuard;
    private final TeacherAgendaService teacherAgendaService;

    @Transactional
    public ApplyLiveScheduleResponse applyRecurringSchedule(Long courseId, ApplyLiveScheduleRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        if (course.getRequiredPlan() != PlanName.PRO_MAX) {
            throw ErrorCode.LIVE_SESSION_NOT_ALLOWED.toException();
        }

        User actor = courseAccessService.requireWeekPlanner(actorId, course);
        liveSessionConflictGuard.lockSchedule(course);

        List<CourseWeek> allWeeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId);
        List<CourseWeek> targetWeeks;
        if (request.getWeekIds() != null && !request.getWeekIds().isEmpty()) {
            Set<Long> requestedIdSet = new HashSet<>(request.getWeekIds());
            targetWeeks = allWeeks.stream()
                    .filter(w -> requestedIdSet.contains(w.getId()))
                    .toList();
        } else {
            targetWeeks = allWeeks;
        }

        int appliedCount = 0;
        int skippedCount = 0;
        List<String> messages = new ArrayList<>();
        List<CourseWeekActivityResponse> createdActivities = new ArrayList<>();

        for (CourseWeek week : targetWeeks) {
            LocalDateTime startsAt = courseActivityService.calculateExactStartsAt(week, request.getDayOfWeek(), request.getLiveStartsAt());
            LocalDateTime endsAt = courseActivityService.calculateExactEndsAt(startsAt, request.getLiveDurationMinutes());

            // Check course conflict
            List<CourseWeekActivity> courseConflicts = courseWeekActivityRepository.findConflictingLiveSessionsInCourse(
                    courseId, startsAt, endsAt, null);
            if (!courseConflicts.isEmpty()) {
                skippedCount++;
                messages.add(String.format("Tuần %d: Bị trùng với buổi học '%s' cùng ngày trong khóa học",
                        week.getWeekNumber(), courseConflicts.get(0).getTitle()));
                continue;
            }

            // Check teacher conflict
            if (course.getTeacher() != null) {
                List<CourseWeekActivity> teacherConflicts = courseWeekActivityRepository.findConflictingLiveSessionsForTeacher(
                        course.getTeacher().getId(), courseId, startsAt, endsAt, null);
                if (!teacherConflicts.isEmpty()) {
                    skippedCount++;
                    messages.add(String.format("Tuần %d: Giáo viên bị trùng ca dạy ở khóa học '%s'",
                            week.getWeekNumber(), teacherConflicts.get(0).getWeek().getCourse().getName()));
                    continue;
                }
            }

            // Create activity
            CourseWeekActivity activity = CourseWeekActivity.builder()
                    .week(week)
                    .dayOfWeek(request.getDayOfWeek())
                    .activityType(CourseActivityType.LIVE_SESSION)
                    .title(request.getTitle())
                    .note(request.getNote())
                    .liveStartsAt(request.getLiveStartsAt())
                    .liveDurationMinutes(request.getLiveDurationMinutes())
                    .liveMeetingUrl(request.getLiveMeetingUrl())
                    .exactStartsAt(startsAt)
                    .exactEndsAt(endsAt)
                    .liveStatus(CourseLiveStatus.SCHEDULED)
                    .createdBy(actor)
                    .sortOrder((short) 0)
                    .build();

            CourseWeekActivity saved = courseWeekActivityRepository.save(activity);
            appliedCount++;
            createdActivities.add(courseWeekService.mapActivityToResponse(saved));
        }

        return ApplyLiveScheduleResponse.builder()
                .appliedCount(appliedCount)
                .skippedCount(skippedCount)
                .messages(messages)
                .createdActivities(createdActivities)
                .build();
    }

    @Transactional
    public LiveSessionJoinResponse joinLiveSession(Long courseId, Long activityId, Long studentId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        if (course.getRequiredPlan() != PlanName.PRO_MAX) {
            throw ErrorCode.LIVE_SESSION_NOT_ALLOWED.toException();
        }

        CourseStudent courseStudent = courseStudentRepository.findByCourseIdAndStudentId(courseId, studentId)
                .filter(cs -> cs.getStatus() == CourseStudentStatus.ACTIVE)
                .orElseThrow(() -> ErrorCode.COURSE_ACCESS_DENIED.toException());
        courseAccessService.requireActiveStudent(studentId, course);

        // Row lock: parallel joins (double tap, retry) queue here, so the second one finds the first's attendance and
        // returns it instead of hitting the unique constraint or adding study minutes twice.
        CourseWeekActivity activity = courseWeekActivityRepository.findByIdForUpdate(activityId)
                .orElseThrow(() -> ErrorCode.LIVE_SESSION_NOT_FOUND.toException());

        if (!activity.getWeek().getCourse().getId().equals(courseId)
                || activity.getActivityType() != CourseActivityType.LIVE_SESSION
                || activity.getWeek().getStatus() != CourseWeekStatus.PUBLISHED
                || activity.getLiveStatus() == CourseLiveStatus.CANCELLED) {
            throw ErrorCode.LIVE_SESSION_NOT_FOUND.toException();
        }

        LocalDateTime startsAt = activity.getExactStartsAt();
        if (startsAt == null) {
            startsAt = courseActivityService.calculateExactStartsAt(activity.getWeek(), activity.getDayOfWeek(), activity.getLiveStartsAt());
            activity.setExactStartsAt(startsAt);
        }
        LocalDateTime endsAt = activity.getExactEndsAt();
        if (endsAt == null && startsAt != null) {
            endsAt = courseActivityService.calculateExactEndsAt(startsAt, activity.getLiveDurationMinutes());
            activity.setExactEndsAt(endsAt);
        }

        LocalDateTime now = LocalDateTime.now();
        if (startsAt != null && now.isBefore(startsAt.minusMinutes(15))) {
            throw ErrorCode.LIVE_SESSION_NOT_STARTED.toException();
        }
        if (endsAt != null && now.isAfter(endsAt)) {
            throw ErrorCode.LIVE_SESSION_ENDED.toException();
        }

        Optional<CourseLiveAttendance> existingOpt = courseLiveAttendanceRepository.findByActivityIdAndStudentId(activityId, studentId);
        CourseLiveAttendance attendance;
        if (existingOpt.isPresent()) {
            attendance = existingOpt.get();
        } else {
            LiveAttendanceStatus status = (startsAt == null || now.isBefore(startsAt.plusMinutes(15)))
                    ? LiveAttendanceStatus.ON_TIME
                    : LiveAttendanceStatus.LATE;
            int studyMinutes = activity.getLiveDurationMinutes() != null ? activity.getLiveDurationMinutes().intValue() : 60;
            attendance = CourseLiveAttendance.builder()
                    .activity(activity)
                    .student(courseStudent.getStudent())
                    .joinedAt(now)
                    .status(status)
                    .studyMinutes(studyMinutes)
                    .build();
            attendance = courseLiveAttendanceRepository.save(attendance);

            // Accumulate study minutes into student_daily_activity
            LocalDate activityDate = startsAt != null ? startsAt.toLocalDate() : now.toLocalDate();
            studentDailyActivityRepository.accumulate(
                    studentId,
                    activityDate,
                    studyMinutes * 60,
                    0,
                    LocalDateTime.now()
            );
        }

        return LiveSessionJoinResponse.builder()
                .activityId(activity.getId())
                .activityTitle(activity.getTitle())
                .meetingUrl(activity.getLiveMeetingUrl())
                .startsAt(startsAt)
                .endsAt(endsAt)
                .attendanceStatus(attendance.getStatus())
                .joinedAt(attendance.getJoinedAt())
                .studyMinutes(attendance.getStudyMinutes())
                .build();
    }

    @Transactional(readOnly = true)
    public LiveAttendanceResponse getLiveAttendances(Long courseId, Long activityId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireWeekPlanner(actorId, course);

        CourseWeekActivity activity = courseWeekActivityRepository.findById(activityId)
                .orElseThrow(() -> ErrorCode.LIVE_SESSION_NOT_FOUND.toException());
        if (!activity.getWeek().getCourse().getId().equals(courseId)
                || activity.getActivityType() != CourseActivityType.LIVE_SESSION) {
            throw ErrorCode.LIVE_SESSION_NOT_FOUND.toException();
        }

        List<CourseStudent> activeStudents = courseStudentRepository.findByCourseIdAndStatus(courseId, CourseStudentStatus.ACTIVE);
        List<CourseLiveAttendance> attendances = courseLiveAttendanceRepository.findByActivityId(activityId);
        Map<Long, CourseLiveAttendance> attByStudent = attendances.stream()
                .collect(Collectors.toMap(a -> a.getStudent().getId(), Function.identity(), (a, b) -> a));

        int attendedCount = 0;
        int lateCount = 0;
        int absentCount = 0;
        List<StudentLiveAttendanceDto> studentDtos = new ArrayList<>();

        for (CourseStudent cs : activeStudents) {
            User student = cs.getStudent();
            CourseLiveAttendance att = attByStudent.get(student.getId());
            LiveAttendanceStatus status;
            LocalDateTime joinedAt = null;
            Integer studyMinutes = 0;
            String note = null;

            if (att != null) {
                status = att.getStatus();
                joinedAt = att.getJoinedAt();
                studyMinutes = att.getStudyMinutes();
                note = att.getNote();
                if (status == LiveAttendanceStatus.ON_TIME) {
                    attendedCount++;
                } else if (status == LiveAttendanceStatus.LATE) {
                    attendedCount++;
                    lateCount++;
                } else if (status == LiveAttendanceStatus.ABSENT) {
                    absentCount++;
                }
            } else {
                status = LiveAttendanceStatus.ABSENT;
                absentCount++;
            }

            studentDtos.add(StudentLiveAttendanceDto.builder()
                    .studentId(student.getId())
                    .studentName(student.getFullName() != null ? student.getFullName() : student.getEmail())
                    .email(student.getEmail())
                    .avatarUrl(student.getAvatarUrl())
                    .status(status)
                    .joinedAt(joinedAt)
                    .studyMinutes(studyMinutes)
                    .note(note)
                    .build());
        }

        return LiveAttendanceResponse.builder()
                .activityId(activity.getId())
                .activityTitle(activity.getTitle())
                .exactStartsAt(activity.getExactStartsAt())
                .exactEndsAt(activity.getExactEndsAt())
                .totalStudents(activeStudents.size())
                .attendedCount(attendedCount)
                .lateCount(lateCount)
                .absentCount(absentCount)
                .students(studentDtos)
                .build();
    }

    @Transactional
    public StudentLiveAttendanceDto updateLiveAttendance(Long courseId, Long activityId, Long studentId, UpdateLiveAttendanceRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireWeekPlanner(actorId, course);

        CourseWeekActivity activity = courseWeekActivityRepository.findById(activityId)
                .orElseThrow(() -> ErrorCode.LIVE_SESSION_NOT_FOUND.toException());
        if (!activity.getWeek().getCourse().getId().equals(courseId)
                || activity.getActivityType() != CourseActivityType.LIVE_SESSION) {
            throw ErrorCode.LIVE_SESSION_NOT_FOUND.toException();
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        CourseLiveAttendance attendance = courseLiveAttendanceRepository.findByActivityIdAndStudentId(activityId, studentId)
                .orElseGet(() -> CourseLiveAttendance.builder()
                        .activity(activity)
                        .student(student)
                        .joinedAt(LocalDateTime.now())
                        .studyMinutes(activity.getLiveDurationMinutes() != null ? activity.getLiveDurationMinutes().intValue() : 60)
                        .build());

        attendance.setStatus(request.getStatus());
        if (request.getNote() != null) {
            attendance.setNote(request.getNote().trim());
        }
        CourseLiveAttendance saved = courseLiveAttendanceRepository.save(attendance);

        return StudentLiveAttendanceDto.builder()
                .studentId(student.getId())
                .studentName(student.getFullName() != null ? student.getFullName() : student.getEmail())
                .email(student.getEmail())
                .avatarUrl(student.getAvatarUrl())
                .status(saved.getStatus())
                .joinedAt(saved.getJoinedAt())
                .studyMinutes(saved.getStudyMinutes())
                .note(saved.getNote())
                .build();
    }

    /** The course teacher's live sessions in all their courses, so whoever plans this course can avoid clashes. */
    @Transactional(readOnly = true)
    public WeekSchedule getTeacherWeek(Long courseId, LocalDate from, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireWeekPlanner(actorId, course);
        List<Long> courseIds = courseRepository.findByTeacherIdOrderByIdAsc(course.getTeacher().getId()).stream()
                .map(Course::getId)
                .toList();
        return teacherAgendaService.liveSchedule(courseIds, from);
    }

    private Course findCourseOrThrow(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
    }
}
