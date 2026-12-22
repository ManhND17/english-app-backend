package com.example.english_app.service.course;

import com.example.english_app.dto.request.course.CopyCourseWeekRequest;
import com.example.english_app.dto.request.course.CreateCourseWeekRequest;
import com.example.english_app.dto.request.course.ReorderCourseWeeksRequest;
import com.example.english_app.dto.request.course.SuggestCourseWeekRequest;
import com.example.english_app.dto.request.course.UpdateCourseWeekRequest;
import com.example.english_app.dto.response.course.CourseWeekActivityResponse;
import com.example.english_app.dto.response.course.CourseWeekDetailResponse;
import com.example.english_app.dto.response.course.CourseWeekResponse;
import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.AssignmentExtension;
import com.example.english_app.repository.course.AssignmentExtensionRepository;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.course.CourseWeek;
import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseStudentStatus;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseLiveStatus;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.LiveAttendanceStatus;
import com.example.english_app.repository.course.CourseLiveAttendanceRepository;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.course.CourseRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import com.example.english_app.repository.course.CourseWeekRepository;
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
    private final AssignmentExtensionRepository assignmentExtensionRepository;
    private final CourseLiveAttendanceRepository courseLiveAttendanceRepository;
    private final LiveSessionConflictGuard liveSessionConflictGuard;
    private final WeekSuggestionService weekSuggestionService;

    @Transactional(readOnly = true)
    public List<CourseWeekResponse> getWeeks(Long courseId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        return courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    /**
     * PUBLISHED weeks only, without the live link (join-live hands it out after the time check). Assignments are resolved
     * for the caller in batch: not-yet-open ones stay hidden and the deadline includes the caller's extension.
     */
    @Transactional(readOnly = true)
    public List<CourseWeekDetailResponse> getPublishedWeekDetailsForStudent(Long courseId, Long studentId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireAlumniViewer(studentId, course);

        List<CourseWeek> weeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId).stream()
                .filter(week -> week.getStatus() == CourseWeekStatus.PUBLISHED)
                .toList();
        if (weeks.isEmpty()) {
            return List.of();
        }

        List<Long> weekIds = weeks.stream().map(CourseWeek::getId).toList();
        Map<Long, List<CourseWeekActivity>> activitiesByWeek = courseWeekActivityRepository
                .findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(weekIds)
                .stream()
                .collect(Collectors.groupingBy(activity -> activity.getWeek().getId()));

        Set<Long> assignmentIds = activitiesByWeek.values().stream()
                .flatMap(List::stream)
                .filter(a -> a.getAssignment() != null)
                .map(a -> a.getAssignment().getId())
                .collect(Collectors.toSet());
        Map<Long, Assignment> assignments = assignmentIds.isEmpty() ? Map.of()
                : assignmentRepository.findAllById(assignmentIds).stream()
                        .collect(Collectors.toMap(Assignment::getId, Function.identity()));
        Map<Long, AssignmentExtension> extensions = assignmentIds.isEmpty() ? Map.of()
                : assignmentExtensionRepository.findByStudentIdAndAssignmentIdIn(studentId, assignmentIds).stream()
                        .collect(Collectors.toMap(ext -> ext.getAssignment().getId(), Function.identity(), (a, b) -> a));
        LocalDateTime now = LocalDateTime.now();
        Set<Long> liveIds = activitiesByWeek.values().stream().flatMap(List::stream)
                .filter(a -> a.getActivityType() == CourseActivityType.LIVE_SESSION)
                .map(CourseWeekActivity::getId)
                .collect(Collectors.toSet());
        Set<Long> attendedLiveIds = liveIds.isEmpty() ? Set.of()
                : courseLiveAttendanceRepository.findByStudentIdAndActivityIdIn(studentId, liveIds).stream()
                        .filter(att -> att.getStatus() == LiveAttendanceStatus.ON_TIME || att.getStatus() == LiveAttendanceStatus.LATE)
                        .map(att -> att.getActivity().getId())
                        .collect(Collectors.toSet());

        return weeks.stream()
                .map(week -> {
                    List<CourseWeekActivity> activities = activitiesByWeek.getOrDefault(week.getId(), List.of());
                    return CourseWeekDetailResponse.builder()
                            .week(mapToResponse(week, activities.size()))
                            .activities(activities.stream()
                                    .map(a -> toStudentActivity(a, assignments, extensions, now, attendedLiveIds))
                                    .collect(Collectors.toList()))
                            .build();
                })
                .collect(Collectors.toList());
    }

    private CourseWeekActivityResponse toStudentActivity(CourseWeekActivity activity, Map<Long, Assignment> assignments,
                                                         Map<Long, AssignmentExtension> extensions, LocalDateTime now,
                                                         Set<Long> attendedLiveIds) {
        CourseWeekActivityResponse response = mapActivityToResponse(activity, true);
        if (activity.getActivityType() == CourseActivityType.LIVE_SESSION) {
            response.setUserAttended(attendedLiveIds.contains(activity.getId()));
        }
        Assignment assignment = activity.getAssignment() == null ? null : assignments.get(activity.getAssignment().getId());
        if (assignment == null || !assignment.isOpenAt(now)) {
            // Not open yet: to the student it does not exist (same rule as the assignment APIs).
            response.setAssignmentId(null);
            response.setHasAssignment(assignment != null);
            return response;
        }
        response.setEffectiveDeadlineAt(AssignmentDeadlines.effective(assignment, extensions.get(assignment.getId())));
        return response;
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
        boolean dateChanged = !Objects.equals(week.getStartDate(), request.getStartDate());
        week.setStartDate(request.getStartDate());
        week.setTitle(request.getTitle());
        week.setGoal(request.getGoal());
        CourseWeek saved = courseWeekRepository.save(week);

        if (dateChanged) {
            liveSessionConflictGuard.lockSchedule(course);
            List<CourseWeekActivity> liveSessions = courseWeekActivityRepository
                    .findByWeekIdOrderByDayOfWeekAscSortOrderAsc(week.getId()).stream()
                    .filter(this::isLiveSessionWithTime)
                    .toList();
            liveSessions.forEach(activity -> rescheduleLiveSession(activity, request.getStartDate()));
            courseWeekActivityRepository.saveAllAndFlush(liveSessions);
            liveSessionConflictGuard.requireNoConflicts(course, liveSessions);
        }
        return mapToResponse(saved);
    }

    private boolean isLiveSessionWithTime(CourseWeekActivity activity) {
        return activity.getActivityType() == CourseActivityType.LIVE_SESSION && activity.getLiveStartsAt() != null;
    }

    private void rescheduleLiveSession(CourseWeekActivity activity, LocalDate weekStart) {
        LocalDateTime startsAt = weekStart.plusDays(activity.getDayOfWeek() - 1L).atTime(activity.getLiveStartsAt());
        int duration = activity.getLiveDurationMinutes() != null ? activity.getLiveDurationMinutes() : 60;
        activity.setExactStartsAt(startsAt);
        activity.setExactEndsAt(startsAt.plusMinutes(duration));
    }

    /**
     * Reorders weeks of a course atomically: swaps weekNumber and startDate slots in two passes to respect
     * uq_course_weeks_course_week, updates "Tuần N" title prefixes if present, and keeps unpublished/unsubmitted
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

        liveSessionConflictGuard.lockSchedule(course);
        List<CourseWeekActivity> movedLiveSessions = new ArrayList<>();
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
                if (isLiveSessionWithTime(activity)) {
                    rescheduleLiveSession(activity, newStartDate);
                    courseWeekActivityRepository.save(activity);
                    movedLiveSessions.add(activity);
                }
            }
        }
        courseWeekRepository.saveAllAndFlush(movedWeeks);
        liveSessionConflictGuard.requireNoConflicts(course, movedLiveSessions);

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

    @Transactional
    public CourseWeekDetailResponse suggestWeek(Long courseId, SuggestCourseWeekRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        User actor = courseAccessService.requireWeekPlanner(actorId, course);

        short nextNumber = request.getWeekNumber() != null
                ? request.getWeekNumber()
                : (short) (courseWeekRepository.countByCourseId(courseId) + 1);

        if (courseWeekRepository.existsByCourseIdAndWeekNumber(courseId, nextNumber)) {
            throw ErrorCode.COURSE_WEEK_EXISTS.toException();
        }

        LocalDate startDate = request.getStartDate();
        String title = request.getTitle() != null && !request.getTitle().isBlank()
                ? request.getTitle().trim()
                : ("Tuần " + nextNumber);

        CourseWeek week = CourseWeek.builder()
                .course(course)
                .weekNumber(nextNumber)
                .startDate(startDate)
                .title(title)
                .goal(request.getGoal() != null ? request.getGoal().trim() : "Lộ trình học theo chuẩn CEFR " + (course.getCefrTarget() != null ? course.getCefrTarget().name() : ""))
                .status(CourseWeekStatus.DRAFT)
                .createdBy(actor)
                .build();
        week = courseWeekRepository.save(week);

        // Find existing activities in this course to avoid duplicates
        List<CourseWeek> existingWeeks = courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId);
        List<Long> weekIds = existingWeeks.stream().map(CourseWeek::getId).toList();
        List<CourseWeekActivity> existingActs = weekIds.isEmpty() ? List.of() :
                courseWeekActivityRepository.findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(weekIds);

        List<CourseWeekActivity> suggestedActivities = weekSuggestionService.suggest(
                course, week, request.getTopicId(), existingActs, actor);
        List<CourseWeekActivity> savedActivities = courseWeekActivityRepository.saveAll(suggestedActivities);

        boolean maskLive = shouldMaskLiveMeetingUrl(course, actorId);
        return CourseWeekDetailResponse.builder()
                .week(mapToResponse(week, savedActivities.size()))
                .activities(savedActivities.stream().map(a -> mapActivityToResponse(a, maskLive)).toList())
                .build();
    }

    @Transactional
    public CourseWeekDetailResponse copyWeek(Long sourceCourseId, Long sourceWeekId, CopyCourseWeekRequest request, Long actorId) {
        Course sourceCourse = findCourseOrThrow(sourceCourseId);
        CourseWeek sourceWeek = findWeekOrThrow(sourceWeekId, sourceCourseId);

        Long targetCourseId = request.getTargetCourseId() != null ? request.getTargetCourseId() : sourceCourseId;
        Course targetCourse = findCourseOrThrow(targetCourseId);
        if (targetCourse.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }
        User actor = courseAccessService.requireWeekPlanner(actorId, targetCourse);

        short nextNumber = request.getTargetWeekNumber() != null
                ? request.getTargetWeekNumber()
                : (short) (courseWeekRepository.countByCourseId(targetCourseId) + 1);

        if (courseWeekRepository.existsByCourseIdAndWeekNumber(targetCourseId, nextNumber)) {
            throw ErrorCode.COURSE_WEEK_EXISTS.toException();
        }

        String title = request.getTitle() != null && !request.getTitle().isBlank()
                ? request.getTitle().trim()
                : ("Tuần " + nextNumber + ": " + stripWeekPrefix(sourceWeek.getTitle()));

        CourseWeek targetWeek = CourseWeek.builder()
                .course(targetCourse)
                .weekNumber(nextNumber)
                .startDate(request.getStartDate())
                .title(title)
                .goal(sourceWeek.getGoal())
                .status(CourseWeekStatus.DRAFT)
                .createdBy(actor)
                .build();
        targetWeek = courseWeekRepository.save(targetWeek);

        List<CourseWeekActivity> sourceActivities = courseWeekActivityRepository
                .findByWeekIdOrderByDayOfWeekAscSortOrderAsc(sourceWeekId);
        List<CourseWeekActivity> copiedActivities = new ArrayList<>();

        for (CourseWeekActivity sa : sourceActivities) {
            // If LIVE_SESSION and target course is not PRO_MAX, skip
            if (sa.getActivityType() == CourseActivityType.LIVE_SESSION && targetCourse.getRequiredPlan() != PlanName.PRO_MAX) {
                continue;
            }

            LocalDateTime exactStartsAt = null;
            LocalDateTime exactEndsAt = null;
            if (sa.getActivityType() == CourseActivityType.LIVE_SESSION && sa.getLiveStartsAt() != null) {
                LocalDate sessionDate = targetWeek.getStartDate().plusDays(sa.getDayOfWeek() - 1);
                exactStartsAt = sessionDate.atTime(sa.getLiveStartsAt());
                int dur = sa.getLiveDurationMinutes() != null ? sa.getLiveDurationMinutes() : 60;
                exactEndsAt = exactStartsAt.plusMinutes(dur);
            }

            CourseWeekActivity ca = CourseWeekActivity.builder()
                    .week(targetWeek)
                    .dayOfWeek(sa.getDayOfWeek())
                    .activityType(sa.getActivityType())
                    .refId(sa.getRefId())
                    .vocabularyIds(sa.getVocabularyIds())
                    .grammarPointId(sa.getGrammarPointId())
                    .materialIds(sa.getMaterialIds())
                    .title(sa.getTitle())
                    .note(sa.getNote())
                    .customDeadlineAt(sa.getCustomDeadlineAt())
                    .liveStartsAt(sa.getLiveStartsAt())
                    .liveDurationMinutes(sa.getLiveDurationMinutes())
                    .liveMeetingUrl(sa.getLiveMeetingUrl())
                    .liveRecordingUrl(null)
                    .exactStartsAt(exactStartsAt)
                    .exactEndsAt(exactEndsAt)
                    .liveStatus(sa.getActivityType() == CourseActivityType.LIVE_SESSION ? CourseLiveStatus.SCHEDULED : null)
                    .sortOrder(sa.getSortOrder())
                    .createdBy(actor)
                    .build();

            copiedActivities.add(ca);
        }

        liveSessionConflictGuard.lockSchedule(targetCourse);
        List<CourseWeekActivity> savedCopies = courseWeekActivityRepository.saveAllAndFlush(copiedActivities);
        liveSessionConflictGuard.requireNoConflicts(targetCourse, savedCopies);

        boolean maskLive = shouldMaskLiveMeetingUrl(targetCourse, actorId);
        return CourseWeekDetailResponse.builder()
                .week(mapToResponse(targetWeek, savedCopies.size()))
                .activities(savedCopies.stream().map(a -> mapActivityToResponse(a, maskLive)).toList())
                .build();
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
                .courseId(week.getCourse().getId())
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
                .customDeadlineAt(activity.getCustomDeadlineAt())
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
                .hasAssignment(activity.getAssignment() != null)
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
                    .map(cs -> cs.getStatus() == CourseStudentStatus.ACTIVE)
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

    private static String stripWeekPrefix(String title) {
        if (title == null) return "";
        return title.replaceFirst("^\\s*(?i)tuần\\s+\\d+\\s*[:\\-–·]?\\s*", "").trim();
    }

    private static Long ownerOf(CourseWeek week) {
        return week.getCreatedBy() != null ? week.getCreatedBy().getId() : null;
    }
}
