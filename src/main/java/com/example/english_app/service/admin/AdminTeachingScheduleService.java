package com.example.english_app.service.admin;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse;
import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse.DayLoad;
import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse.TeacherLoad;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.course.TeacherAgendaService;
import com.example.english_app.service.course.TeacherDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminTeachingScheduleService {

    private static final int WEEK_DAYS = 7;
    private static final int DEFAULT_LIVE_MINUTES = 60;
    private static final Set<CourseStatus> RUNNING = Set.of(CourseStatus.ENROLLING, CourseStatus.IN_PROGRESS);

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseWeekActivityRepository activityRepository;
    private final TeacherDashboardService dashboardService;
    private final TeacherAgendaService agendaService;

    /** {@code from} defaults to this week's Monday. */
    public AdminTeachingScheduleResponse week(LocalDate from) {
        LocalDate start = from != null ? from : thisMonday();
        List<User> teachers = userRepository.findActiveByRole(Role.TEACHER);
        Map<Long, List<Course>> coursesByTeacher = courseRepository.findAllByIsActiveTrue().stream()
                .filter(course -> course.getTeacher() != null)
                .collect(Collectors.groupingBy(course -> course.getTeacher().getId()));
        List<Long> courseIds = coursesByTeacher.values().stream().flatMap(List::stream).map(Course::getId).toList();
        Map<Long, List<CourseWeekActivity>> sessionsByTeacher = courseIds.isEmpty() ? Map.of() : activityRepository
                .findLiveSessionsStartingBetween(courseIds, start.atStartOfDay(), start.plusDays(WEEK_DAYS).atStartOfDay())
                .stream()
                .filter(session -> session.getLiveStatus() != CourseLiveStatus.CANCELLED)
                .collect(Collectors.groupingBy(session -> session.getWeek().getCourse().getTeacher().getId()));

        List<TeacherLoad> rows = teachers.stream()
                .map(teacher -> load(teacher, coursesByTeacher.getOrDefault(teacher.getId(), List.of()),
                        sessionsByTeacher.getOrDefault(teacher.getId(), List.of()), start))
                .toList();
        return new AdminTeachingScheduleResponse(start, start.plusDays(WEEK_DAYS - 1L), rows);
    }

    /** One teacher's week as the teacher sees it: live sessions (cancelled ones included) and deadlines. */
    public WeekSchedule teacherWeek(Long teacherId, LocalDate from) {
        userRepository.findById(teacherId)
                .filter(user -> user.getRole() == Role.TEACHER)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        return agendaService.schedule(dashboardService.scope(teacherId, null), from);
    }

    private static TeacherLoad load(User teacher, List<Course> courses, List<CourseWeekActivity> sessions,
            LocalDate start) {
        List<DayLoad> days = new ArrayList<>(WEEK_DAYS);
        for (int offset = 0; offset < WEEK_DAYS; offset++) {
            LocalDate date = start.plusDays(offset);
            List<CourseWeekActivity> onDay = sessions.stream()
                    .filter(session -> session.getExactStartsAt().toLocalDate().equals(date))
                    .toList();
            days.add(new DayLoad(date, onDay.size(), onDay.stream().mapToInt(AdminTeachingScheduleService::minutes).sum()));
        }
        int running = (int) courses.stream().filter(course -> RUNNING.contains(course.getStatus())).count();
        return new TeacherLoad(teacher.getId(), teacher.getFullName(), teacher.getEmail(), teacher.getAvatarUrl(),
                running, sessions.size(), sessions.stream().mapToInt(AdminTeachingScheduleService::minutes).sum(),
                clashes(sessions), days);
    }

    private static int clashes(List<CourseWeekActivity> sessions) {
        int count = 0;
        for (int i = 0; i < sessions.size(); i++) {
            for (int j = i + 1; j < sessions.size(); j++) {
                if (overlap(sessions.get(i), sessions.get(j))) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean overlap(CourseWeekActivity a, CourseWeekActivity b) {
        LocalDateTime aEnd = a.getExactStartsAt().plusMinutes(minutes(a));
        LocalDateTime bEnd = b.getExactStartsAt().plusMinutes(minutes(b));
        return a.getExactStartsAt().isBefore(bEnd) && b.getExactStartsAt().isBefore(aEnd);
    }

    private static int minutes(CourseWeekActivity session) {
        Short duration = session.getLiveDurationMinutes();
        return duration == null ? DEFAULT_LIVE_MINUTES : duration.intValue();
    }

    private static LocalDate thisMonday() {
        return AppTimeZone.now().toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
