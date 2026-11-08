package com.example.english_app.service.classroom;

import com.example.english_app.dto.request.classroom.CourseWeekActivityRequest;
import com.example.english_app.dto.request.classroom.MoveCourseWeekActivityRequest;
import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;

@Service
@RequiredArgsConstructor
public class CourseActivityService {

    private final CourseRepository courseRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final CourseAccessService courseAccessService;
    private final CourseWeekService courseWeekService;
    private final AssignmentReferenceService referenceService;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final GrammarPointRepository grammarPointRepository;
    private final VocabularyRepository vocabularyRepository;

    @Transactional
    public CourseWeekActivityResponse addActivity(Long courseId, Long weekId, CourseWeekActivityRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        User actor = courseAccessService.requireWeekPlanner(actorId, course);
        CourseWeek week = findWeekOrThrow(weekId, courseId);

        validateActivity(course, request);

        CourseWeekActivity activity = CourseWeekActivity.builder()
                .week(week)
                .dayOfWeek(request.getDayOfWeek())
                .activityType(request.getActivityType())
                .refId(request.getRefId())
                .vocabularyIds(request.getVocabularyIds())
                .grammarPointId(request.getGrammarPointId())
                .materialIds(request.getMaterialIds())
                .title(request.getTitle())
                .note(request.getNote())
                .liveStartsAt(request.getLiveStartsAt())
                .liveDurationMinutes(request.getLiveDurationMinutes())
                .liveMeetingUrl(request.getLiveMeetingUrl())
                .liveRecordingUrl(request.getLiveRecordingUrl())
                .sortOrder(request.getSortOrder() != null ? request.getSortOrder() : 0)
                .createdBy(actor)
                .build();

        return courseWeekService.mapActivityToResponse(courseWeekActivityRepository.save(activity));
    }

    @Transactional
    public CourseWeekActivityResponse updateActivity(Long courseId, Long weekId, Long activityId, CourseWeekActivityRequest request, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        findWeekOrThrow(weekId, courseId);
        CourseWeekActivity activity = findActivityOrThrow(activityId, weekId);
        courseAccessService.requirePlanOwner(actorId, course, ownerOf(activity));

        // Check if submissions exist for this activity's assignment
        Assignment assignment = activity.getAssignment();
        if (assignment != null && assignmentSubmissionRepository.existsByAssignmentId(assignment.getId())) {
            // As per design 6.1: if already has submissions, only title and note can be changed
            if (activity.getActivityType() != request.getActivityType()
                    || !Objects.equals(activity.getRefId(), request.getRefId())
                    || !Objects.equals(activity.getVocabularyIds(), request.getVocabularyIds())
                    || !Objects.equals(activity.getGrammarPointId(), request.getGrammarPointId())) {
                throw ErrorCode.WEEK_ACTIVITY_LOCKED.toException();
            }
        }

        validateActivity(course, request);

        activity.setDayOfWeek(request.getDayOfWeek());
        activity.setActivityType(request.getActivityType());
        activity.setRefId(request.getRefId());
        activity.setVocabularyIds(request.getVocabularyIds());
        activity.setGrammarPointId(request.getGrammarPointId());
        activity.setMaterialIds(request.getMaterialIds());
        activity.setTitle(request.getTitle());
        activity.setNote(request.getNote());
        activity.setLiveStartsAt(request.getLiveStartsAt());
        activity.setLiveDurationMinutes(request.getLiveDurationMinutes());
        activity.setLiveMeetingUrl(request.getLiveMeetingUrl());
        activity.setLiveRecordingUrl(request.getLiveRecordingUrl());
        if (request.getSortOrder() != null) {
            activity.setSortOrder(request.getSortOrder());
        }

        // Also sync assignment title & description if assignment exists
        if (assignment != null) {
            assignment.setTitle(activity.getTitle());
            assignment.setDescription(activity.getNote());
            assignmentRepository.save(assignment);
        }

        return courseWeekService.mapActivityToResponse(courseWeekActivityRepository.save(activity));
    }

    /**
     * Moves an activity to another week and/or day of week and normalizes sortOrder within affected days.
     * Changing week or day is blocked once students have submitted the linked assignment; moving out of a
     * published week into a draft week removes the unsubmitted assignment so students do not see draft items.
     */
    @Transactional
    public CourseWeekActivityResponse moveActivity(
            Long courseId,
            Long sourceWeekId,
            Long activityId,
            MoveCourseWeekActivityRequest request,
            Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        findWeekOrThrow(sourceWeekId, courseId);
        CourseWeek targetWeek = findWeekOrThrow(request.getTargetWeekId(), courseId);
        CourseWeekActivity activity = findActivityOrThrow(activityId, sourceWeekId);
        courseAccessService.requirePlanOwner(actorId, course, ownerOf(activity));

        Short oldDay = activity.getDayOfWeek();
        boolean crossWeek = !targetWeek.getId().equals(sourceWeekId);
        boolean dayChanged = !Objects.equals(oldDay, request.getDayOfWeek());

        Assignment assignment = activity.getAssignment();
        if ((crossWeek || dayChanged) && assignment != null
                && assignmentSubmissionRepository.existsByAssignmentId(assignment.getId())) {
            throw new AppException(ErrorCode.WEEK_ACTIVITY_LOCKED,
                    "Không thể chuyển sang ngày hoặc tuần khác vì hoạt động này đã có học viên nộp bài");
        }

        List<CourseWeekActivity> targetDayActivities = new ArrayList<>(
                courseWeekActivityRepository.findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(
                        targetWeek.getId(), request.getDayOfWeek()));
        targetDayActivities.removeIf(item -> item.getId().equals(activity.getId()));

        activity.setWeek(targetWeek);
        activity.setDayOfWeek(request.getDayOfWeek());

        int insertIndex = request.getSortOrder() == null
                ? targetDayActivities.size()
                : Math.max(0, Math.min(request.getSortOrder(), targetDayActivities.size()));
        targetDayActivities.add(insertIndex, activity);

        for (int i = 0; i < targetDayActivities.size(); i++) {
            targetDayActivities.get(i).setSortOrder((short) i);
        }

        if (crossWeek || dayChanged) {
            List<CourseWeekActivity> sourceRemaining = new ArrayList<>();
            for (CourseWeekActivity item : courseWeekActivityRepository
                    .findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(sourceWeekId, oldDay)) {
                if (!item.getId().equals(activity.getId())) {
                    sourceRemaining.add(item);
                }
            }
            for (int i = 0; i < sourceRemaining.size(); i++) {
                sourceRemaining.get(i).setSortOrder((short) i);
            }
            if (!sourceRemaining.isEmpty()) {
                courseWeekActivityRepository.saveAll(sourceRemaining);
            }
        }

        if (assignment != null && (crossWeek || dayChanged)) {
            if (crossWeek && targetWeek.getStatus() == CourseWeekStatus.DRAFT) {
                activity.setAssignment(null);
                assignment.setWeekActivityId(null);
                courseWeekActivityRepository.saveAll(targetDayActivities);
                courseWeekActivityRepository.flush();
                assignmentRepository.delete(assignment);
                return courseWeekService.mapActivityToResponse(activity);
            } else {
                LocalDate activityDate = targetWeek.getStartDate().plusDays(request.getDayOfWeek() - 1);
                assignment.setAvailableFrom(activityDate.atStartOfDay());
                assignment.setDeadlineAt(targetWeek.getStartDate().plusDays(6).atTime(23, 59, 59));
                assignmentRepository.save(assignment);
            }
        }

        courseWeekActivityRepository.saveAll(targetDayActivities);
        return courseWeekService.mapActivityToResponse(activity);
    }

    @Transactional
    public void deleteActivity(Long courseId, Long weekId, Long activityId, Long actorId) {
        Course course = findCourseOrThrow(courseId);
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        findWeekOrThrow(weekId, courseId);
        CourseWeekActivity activity = findActivityOrThrow(activityId, weekId);
        courseAccessService.requirePlanOwner(actorId, course, ownerOf(activity));

        Assignment assignment = activity.getAssignment();
        if (assignment != null) {
            if (assignmentSubmissionRepository.existsByAssignmentId(assignment.getId())) {
                // If has submissions: keep assignment as a standalone supplemental assignment
                activity.setAssignment(null);
                assignment.setWeekActivityId(null);
                assignmentRepository.save(assignment);
            } else {
                activity.setAssignment(null);
                assignmentRepository.delete(assignment);
            }
        }

        courseWeekActivityRepository.delete(activity);
    }

    /**
     * The activity must point at content students can use (design 6.2): either library, the right kind, published;
     * a material or attachment must belong to this course; a live session only in a Pro Max class, with time and link.
     */
    private void validateActivity(Course course, CourseWeekActivityRequest request) {
        CourseActivityType type = request.getActivityType();
        if (type == null || request.getDayOfWeek() == null || request.getDayOfWeek() < 1 || request.getDayOfWeek() > 7) {
            throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
        }
        switch (type) {
            case LIVE_SESSION -> {
                if (course.getRequiredPlan() != PlanName.PRO_MAX) {
                    throw ErrorCode.LIVE_SESSION_NOT_ALLOWED.toException();
                }
                String url = request.getLiveMeetingUrl();
                if (request.getLiveStartsAt() == null || request.getLiveDurationMinutes() == null
                        || request.getLiveDurationMinutes() <= 0 || url == null
                        || !(url.startsWith("https://") || url.startsWith("http://"))) {
                    throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
                }
            }
            case MATERIAL -> requireCourseMaterial(course, request.getRefId());
            default -> {
                ModuleType moduleType = ModuleType.valueOf(type.name());
                try {
                    referenceService.validateTarget(moduleType, request.getRefId());
                } catch (AppException invalid) {
                    throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
                }
                if (type == CourseActivityType.VOCABULARY) validateWords(request);
                if (type == CourseActivityType.GRAMMAR && request.getGrammarPointId() != null
                        && (request.getGrammarPointId() > Short.MAX_VALUE
                        || !grammarPointRepository.existsById(request.getGrammarPointId().shortValue()))) {
                    throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
                }
            }
        }
        if (request.getMaterialIds() != null) {
            request.getMaterialIds().forEach(id -> requireCourseMaterial(course, id));
        }
    }

    /** Picked words must be published words of the activity's topic; none picked = the whole topic. */
    private void validateWords(CourseWeekActivityRequest request) {
        List<Long> picked = request.getVocabularyIds();
        if (picked == null) return;
        List<Long> topicWords = vocabularyRepository
                .findByTopicIdAndStatusOrderById(request.getRefId().shortValue(), VocabularyStatus.PUBLISHED).stream()
                .map(Vocabulary::getId).toList();
        if (picked.isEmpty() || !new HashSet<>(topicWords).containsAll(picked)) {
            throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
        }
    }

    private void requireCourseMaterial(Course course, Long materialId) {
        boolean ofCourse = materialId != null && teachingMaterialRepository.findById(materialId)
                .filter(m -> m.getCourse() != null && m.getCourse().getId().equals(course.getId()))
                .isPresent();
        if (!ofCourse) throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
    }

    private static Long ownerOf(CourseWeekActivity activity) {
        return activity.getCreatedBy() != null ? activity.getCreatedBy().getId() : null;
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

    private CourseWeekActivity findActivityOrThrow(Long activityId, Long weekId) {
        CourseWeekActivity activity = courseWeekActivityRepository.findById(activityId)
                .orElseThrow(() -> ErrorCode.WEEK_ACTIVITY_INVALID.toException());
        if (!activity.getWeek().getId().equals(weekId)) {
            throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
        }
        return activity;
    }
}

