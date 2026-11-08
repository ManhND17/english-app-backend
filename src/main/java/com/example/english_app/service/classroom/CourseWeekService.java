package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.CreateCourseWeekRequest;
import com.example.english_app.dto.request.classroom.ReorderCourseWeeksRequest;
import com.example.english_app.dto.request.classroom.UpdateCourseWeekRequest;
import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.dto.response.classroom.CourseWeekDetailResponse;
import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourseWeekService {

    private final CourseRepository courseRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final CourseAccessService courseAccessService;
    private final UserRepository userRepository;
    private final CourseStudentRepository courseStudentRepository;

    @Transactional(readOnly = true)
    public List<CourseWeekResponse> getWeeks(Long courseId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        return courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<CourseWeekDetailResponse> getWeekDetails(Long courseId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        List<CourseWeek> weeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId);
        if (weeks.isEmpty()) {
            return List.of();
        }

        boolean maskLive = shouldMaskLiveMeetingUrl(course, actorId);
        List<Long> weekIds = weeks.stream().map(CourseWeek::getId).toList();
        Map<Long, List<CourseWeekActivity>> activitiesByWeek = courseWeekActivityRepository
                .findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(weekIds)
                .stream()
                .collect(Collectors.groupingBy(activity -> activity.getWeek().getId()));

        return weeks.stream()
                .map(week -> {
                    List<CourseWeekActivity> activities = activitiesByWeek.getOrDefault(week.getId(), List.of());
                    return CourseWeekDetailResponse.builder()
                            .week(mapToResponse(week, activities.size()))
                            .activities(activities.stream().map(a -> mapActivityToResponse(a, maskLive)).collect(Collectors.toList()))
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CourseWeekDetailResponse getWeekDetail(Long courseId, Long weekId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        boolean maskLive = shouldMaskLiveMeetingUrl(course, actorId);
        CourseWeek week = findWeekOrThrow(weekId, courseId);
        List<CourseWeekActivity> activities = courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(weekId);

        return CourseWeekDetailResponse.builder()
                .week(mapToResponse(week))
                .activities(activities.stream().map(a -> mapActivityToResponse(a, maskLive)).collect(Collectors.toList()))
                .build();
    }

    @Transactional
    public CourseWeekResponse createWeek(Long courseId, CreateCourseWeekRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        User actor = courseAccessService.requireWeekPlanner(actorId, course);

        if (courseWeekRepository.existsByCourseIdAndWeekNumber(courseId, request.getWeekNumber())) {
            throw ErrorCode.COURSE_WEEK_EXISTS.toException();
        }

        CourseWeek week = CourseWeek.builder()
                .course(course)
                .weekNumber(request.getWeekNumber())
                .startDate(request.getStartDate())
                .title(request.getTitle())
                .goal(request.getGoal())
                .status(CourseWeekStatus.DRAFT)
                .createdBy(actor)
                .build();

        return mapToResponse(courseWeekRepository.save(week));
    }

    @Transactional
    public CourseWeekResponse updateWeek(Long courseId, Long weekId, UpdateCourseWeekRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        CourseWeek week = findWeekOrThrow(weekId, courseId);
        courseAccessService.requirePlanOwner(actorId, course, ownerOf(week));
        week.setStartDate(request.getStartDate());
        week.setTitle(request.getTitle());
        week.setGoal(request.getGoal());

        return mapToResponse(courseWeekRepository.save(week));
    }

    /**
     * Reorders weeks of a course atomically: swaps weekNumber and startDate slots in two passes to respect
     * uq_course_weeks_class_week, updates "Tuần N" title prefixes if present, and keeps unpublished/unsubmitted
     * assignment dates aligned with the new week schedule.
     */
    @Transactional
    public List<CourseWeekResponse> reorderWeeks(Long courseId, ReorderCourseWeeksRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        courseAccessService.requireWeekPlanner(actorId, course);

        List<CourseWeek> existing = courseWeekRepository.findByCourseIdForUpdate(courseId);
        List<Long> requestedIds = request.getWeekIds();
        Set<Long> uniqueRequested = new LinkedHashSet<>(requestedIds);
        Map<Long, CourseWeek> byId = existing.stream()
                .collect(Collectors.toMap(CourseWeek::getId, Function.identity()));
        if (uniqueRequested.size() != requestedIds.size() || !byId.keySet().equals(uniqueRequested)) {
            throw new AppException(ErrorCode.VALIDATION_FAILED, "Danh sách tuần học không hợp lệ hoặc không khớp với khóa học");
        }

        List<CourseWeek> reordered = requestedIds.stream().map(byId::get).toList();
        List<Short> targetNumbers = existing.stream().map(CourseWeek::getWeekNumber).toList();
        List<LocalDate> targetDates = existing.stream().map(CourseWeek::getStartDate).toList();

        List<Integer> movedIndices = new ArrayList<>();
        for (int i = 0; i < reordered.size(); i++) {
            CourseWeek week = reordered.get(i);
            if (!Objects.equals(week.getWeekNumber(), targetNumbers.get(i))
                    || !Objects.equals(week.getStartDate(), targetDates.get(i))) {
                movedIndices.add(i);
            }
        }
        if (movedIndices.isEmpty()) {
            return existing.stream().map(this::mapToResponse).collect(Collectors.toList());
        }

        Map<Long, List<CourseWeekActivity>> activitiesByMovedWeek = new HashMap<>();
        Map<Long, Short> oldNumbers = new HashMap<>();
        for (int idx : movedIndices) {
            CourseWeek week = reordered.get(idx);
            courseAccessService.requirePlanOwner(actorId, course, ownerOf(week));
            List<CourseWeekActivity> activities = courseWeekActivityRepository
                    .findByWeekIdOrderByDayOfWeekAscSortOrderAsc(week.getId());
            for (CourseWeekActivity activity : activities) {
                if (activity.getAssignment() != null
                        && assignmentSubmissionRepository.existsByAssignmentId(activity.getAssignment().getId())) {
                    throw new AppException(ErrorCode.COURSE_WEEK_HAS_SUBMISSIONS,
                            "Không thể đổi vị trí tuần học đã có học viên nộp bài");
                }
            }
            activitiesByMovedWeek.put(week.getId(), activities);
            oldNumbers.put(week.getId(), week.getWeekNumber());
        }

        List<CourseWeek> movedWeeks = movedIndices.stream().map(reordered::get).toList();
        for (int k = 0; k < movedWeeks.size(); k++) {
            movedWeeks.get(k).setWeekNumber((short) -(k + 1));
        }
        courseWeekRepository.saveAllAndFlush(movedWeeks);

        for (int idx : movedIndices) {
            CourseWeek week = reordered.get(idx);
            Short oldNumber = oldNumbers.get(week.getId());
            Short newNumber = targetNumbers.get(idx);
            LocalDate newStartDate = targetDates.get(idx);
            week.setWeekNumber(newNumber);
            week.setStartDate(newStartDate);
            week.setTitle(replaceWeekNumberPrefix(week.getTitle(), oldNumber, newNumber));

            List<CourseWeekActivity> activities = activitiesByMovedWeek.getOrDefault(week.getId(), List.of());
            for (CourseWeekActivity activity : activities) {
                Assignment assignment = activity.getAssignment();
                if (assignment != null) {
                    LocalDate activityDate = newStartDate.plusDays(activity.getDayOfWeek() - 1);
                    assignment.setAvailableFrom(activityDate.atStartOfDay());
                    assignment.setDeadlineAt(newStartDate.plusDays(6).atTime(23, 59, 59));
                    assignmentRepository.save(assignment);
                }
                if (activity.getActivityType() == CourseActivityType.LIVE_SESSION && activity.getLiveStartsAt() != null) {
                    LocalDate sessionDate = newStartDate.plusDays(activity.getDayOfWeek() - 1);
                    LocalDateTime startsAt = sessionDate.atTime(activity.getLiveStartsAt());
                    activity.setExactStartsAt(startsAt);
                    int duration = activity.getLiveDurationMinutes() != null ? activity.getLiveDurationMinutes() : 60;
                    activity.setExactEndsAt(startsAt.plusMinutes(duration));
                    courseWeekActivityRepository.save(activity);
                }
            }
        }
        courseWeekRepository.saveAllAndFlush(movedWeeks);

        return reordered.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    @Transactional
    public void deleteWeek(Long courseId, Long weekId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        CourseWeek week = findWeekOrThrow(weekId, courseId);
        courseAccessService.requirePlanOwner(actorId, course, ownerOf(week));
        List<CourseWeekActivity> activities = courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(weekId);

        // Check if any activity has submissions
        for (CourseWeekActivity activity : activities) {
            if (activity.getAssignment() != null && assignmentSubmissionRepository.existsByAssignmentId(activity.getAssignment().getId())) {
                throw ErrorCode.COURSE_WEEK_HAS_SUBMISSIONS.toException();
            }
        }

        // Clean up linked assignments
        for (CourseWeekActivity activity : activities) {
            Assignment assignment = activity.getAssignment();
            if (assignment != null) {
                activity.setAssignment(null);
                assignmentRepository.delete(assignment);
            }
        }

        courseWeekRepository.delete(week);
    }

    private Course findCourseOrThrow(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
    }

    private CourseWeek findWeekOrThrow(Long weekId, Long courseId) {
        CourseWeek week = courseWeekRepository.findById(weekId)
                .orElseThrow(() -> ErrorCode.COURSE_WEEK_NOT_FOUND.toException());
        if (!week.getCourse().getId().equals(courseId)) {
            throw ErrorCode.COURSE_WEEK_NOT_FOUND.toException();
        }
        return week;
    }

    public CourseWeekResponse mapToResponse(CourseWeek week) {
        long activityCount = courseWeekActivityRepository.countByWeekId(week.getId());
        return mapToResponse(week, (int) activityCount);
    }

    public CourseWeekResponse mapToResponse(CourseWeek week, int activityCount) {
        return CourseWeekResponse.builder()
                .id(week.getId())
                .classId(week.getCourse().getId())
                .weekNumber(week.getWeekNumber())
                .startDate(week.getStartDate())
                .title(week.getTitle())
                .goal(week.getGoal())
                .status(week.getStatus())
                .publishedAt(week.getPublishedAt())
                .createdBy(week.getCreatedBy() != null ? week.getCreatedBy().getId() : null)
                .activityCount(activityCount)
                .createdAt(week.getCreatedAt())
                .updatedAt(week.getUpdatedAt())
                .build();
    }

    public CourseWeekActivityResponse mapActivityToResponse(CourseWeekActivity activity) {
        return mapActivityToResponse(activity, false);
    }

    public CourseWeekActivityResponse mapActivityToResponse(CourseWeekActivity activity, boolean maskLiveUrl) {
        String meetingUrl = maskLiveUrl ? null : activity.getLiveMeetingUrl();
        CourseLiveStatus computedLiveStatus = activity.getLiveStatus();
        if (activity.getActivityType() == CourseActivityType.LIVE_SESSION) {
            if (activity.getLiveStatus() != CourseLiveStatus.CANCELLED && activity.getExactStartsAt() != null && activity.getExactEndsAt() != null) {
                LocalDateTime now = LocalDateTime.now();
                if (now.isBefore(activity.getExactStartsAt().minusMinutes(15))) {
                    computedLiveStatus = CourseLiveStatus.SCHEDULED;
                } else if (!now.isAfter(activity.getExactEndsAt())) {
                    computedLiveStatus = CourseLiveStatus.LIVE_NOW;
                } else {
                    computedLiveStatus = CourseLiveStatus.COMPLETED;
                }
            }
        }

        return CourseWeekActivityResponse.builder()
                .id(activity.getId())
                .weekId(activity.getWeek().getId())
                .dayOfWeek(activity.getDayOfWeek())
                .activityType(activity.getActivityType())
                .refId(activity.getRefId())
                .vocabularyIds(activity.getVocabularyIds())
                .grammarPointId(activity.getGrammarPointId())
                .materialIds(activity.getMaterialIds())
                .title(activity.getTitle())
                .note(activity.getNote())
                .liveStartsAt(activity.getLiveStartsAt())
                .liveDurationMinutes(activity.getLiveDurationMinutes())
                .liveMeetingUrl(meetingUrl)
                .liveRecordingUrl(activity.getLiveRecordingUrl())
                .exactStartsAt(activity.getExactStartsAt())
                .exactEndsAt(activity.getExactEndsAt())
                .liveStatus(computedLiveStatus)
                .rescheduleReason(activity.getRescheduleReason())
                .sortOrder(activity.getSortOrder())
                .assignmentId(activity.getAssignment() != null ? activity.getAssignment().getId() : null)
                .createdBy(activity.getCreatedBy() != null ? activity.getCreatedBy().getId() : null)
                .createdAt(activity.getCreatedAt())
                .updatedAt(activity.getUpdatedAt())
                .build();
    }

    private boolean shouldMaskLiveMeetingUrl(Course course, Long actorId) {
        if (course.getStatus() == CourseStatus.ENDED) {
            return true;
        }
        if (actorId == null) {
            return true;
        }
        return userRepository.findById(actorId).map(u -> {
            if (u.getRole() == Role.ADMIN) return false;
            if (u.getRole() == Role.TEACHER && course.getTeacher() != null && course.getTeacher().getId().equals(actorId)) {
                return false;
            }
            return !courseStudentRepository.findByCourseIdAndStudentId(course.getId(), actorId)
                    .map(cs -> cs.getStatus() == ClassStudentStatus.ACTIVE)
                    .orElse(false);
        }).orElse(true);
    }

    private static String replaceWeekNumberPrefix(String title, Short oldNumber, Short newNumber) {
        if (title == null || oldNumber == null || newNumber == null || Objects.equals(oldNumber, newNumber)) {
            return title;
        }
        Pattern pattern = Pattern.compile(
                "^\\s*tuần\\s+" + oldNumber + "(?=\\s*(?:$|[:\\-–·]))",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        Matcher matcher = pattern.matcher(title);
        if (!matcher.find()) {
            return title;
        }
        return "Tuần " + newNumber + title.substring(matcher.end());
    }

    private static Long ownerOf(CourseWeek week) {
        return week.getCreatedBy() != null ? week.getCreatedBy().getId() : null;
    }
}
