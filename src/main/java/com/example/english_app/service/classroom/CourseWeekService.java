package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.CreateCourseWeekRequest;
import com.example.english_app.dto.request.classroom.UpdateCourseWeekRequest;
import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.dto.response.classroom.CourseWeekDetailResponse;
import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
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

    @Transactional(readOnly = true)
    public List<CourseWeekResponse> getWeeks(Long courseId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        return courseWeekRepository.findByCourseIdOrderByWeekNumberAsc(courseId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CourseWeekDetailResponse getWeekDetail(Long courseId, Long weekId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        courseAccessService.requireCourseViewer(actorId, course);

        CourseWeek week = findWeekOrThrow(weekId, courseId);
        List<CourseWeekActivity> activities = courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(weekId);

        return CourseWeekDetailResponse.builder()
                .week(mapToResponse(week))
                .activities(activities.stream().map(this::mapActivityToResponse).collect(Collectors.toList()))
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
                .activityCount((int) activityCount)
                .createdAt(week.getCreatedAt())
                .updatedAt(week.getUpdatedAt())
                .build();
    }

    public CourseWeekActivityResponse mapActivityToResponse(CourseWeekActivity activity) {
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
                .liveMeetingUrl(activity.getLiveMeetingUrl())
                .liveRecordingUrl(activity.getLiveRecordingUrl())
                .sortOrder(activity.getSortOrder())
                .assignmentId(activity.getAssignment() != null ? activity.getAssignment().getId() : null)
                .createdBy(activity.getCreatedBy() != null ? activity.getCreatedBy().getId() : null)
                .createdAt(activity.getCreatedAt())
                .updatedAt(activity.getUpdatedAt())
                .build();
    }

    private static Long ownerOf(CourseWeek week) {
        return week.getCreatedBy() != null ? week.getCreatedBy().getId() : null;
    }
}
