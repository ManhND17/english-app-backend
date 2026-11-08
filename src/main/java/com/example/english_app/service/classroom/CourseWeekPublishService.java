package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.enums.ModuleType;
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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.subscription.PlanAccessService;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CourseWeekPublishService {

    private final CourseRepository courseRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final CourseAccessService courseAccessService;
    private final CourseWeekService courseWeekService;
    private final VocabularyAssignmentService vocabularyAssignmentService;
    private final CourseStudentRepository courseStudentRepository;
    private final PlanAccessService planAccessService;
    private final NotificationOutboxService notificationOutboxService;

    @Transactional
    public CourseWeekResponse publishWeek(Long courseId, Long weekId, Long actorId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        if (course.getStatus() == CourseStatus.ENDED) {
            throw ErrorCode.COURSE_CLOSED.toException();
        }

        courseAccessService.requireWeekPlanner(actorId, course);

        // Pessimistic write lock on the week row
        CourseWeek week = courseWeekRepository.findByIdForUpdate(weekId)
                .orElseThrow(() -> ErrorCode.COURSE_WEEK_NOT_FOUND.toException());

        if (!week.getCourse().getId().equals(courseId)) {
            throw ErrorCode.COURSE_WEEK_NOT_FOUND.toException();
        }

        List<CourseWeekActivity> activities = courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(weekId);
        if (activities.isEmpty()) {
            throw ErrorCode.VALIDATION_FAILED.toException("A week must have at least one activity before publishing");
        }
        boolean firstPublish = week.getStatus() != CourseWeekStatus.PUBLISHED;

        LocalDate sunday = week.getStartDate().plusDays(6);
        LocalDateTime deadlineAt = sunday.atTime(23, 59, 59);

        for (CourseWeekActivity activity : activities) {
            if (activity.getActivityType() == CourseActivityType.MATERIAL
                    || activity.getActivityType() == CourseActivityType.LIVE_SESSION) {
                continue; // Non-gradable activities do not generate assignments
            }

            ModuleType moduleType = mapActivityTypeToModuleType(activity.getActivityType());
            LocalDate activityDate = week.getStartDate().plusDays(activity.getDayOfWeek() - 1);
            LocalDateTime availableFrom = activityDate.atStartOfDay();

            LocalDateTime resolvedDeadlineAt;
            if (activity.getCustomDeadlineAt() != null) {
                resolvedDeadlineAt = activity.getCustomDeadlineAt();
            } else if (activity.getDayOfWeek() >= 5) {
                // Friday..Sunday activities: deadline is Sunday of NEXT week to guarantee enough study time
                LocalDate nextSunday = week.getStartDate().plusDays(13);
                resolvedDeadlineAt = nextSunday.atTime(23, 59, 59);
            } else {
                resolvedDeadlineAt = deadlineAt;
            }

            Assignment assignment = activity.getAssignment();
            if (assignment == null) {
                // Generate a new assignment for this activity
                assignment = Assignment.builder()
                        .course(course)
                        .teacher(course.getTeacher())
                        .title(activity.getTitle())
                        .description(activity.getNote())
                        .moduleType(moduleType)
                        .refId(activity.getRefId())
                        .vocabularyIds(activity.getVocabularyIds())
                        .availableFrom(availableFrom)
                        .deadlineAt(resolvedDeadlineAt)
                        .weekActivityId(activity.getId())
                        .contentUpdatedAt(LocalDateTime.now())
                        .build();

                fixWords(assignment, activity);
                Assignment savedAssignment = assignmentRepository.save(assignment);
                activity.setAssignment(savedAssignment);
                courseWeekActivityRepository.save(activity);
            } else {
                // Title and note always follow the plan; content and dates only while nobody has submitted.
                assignment.setTitle(activity.getTitle());
                assignment.setDescription(activity.getNote());
                if (!assignmentSubmissionRepository.existsByAssignmentId(assignment.getId())) {
                    boolean contentChanged = assignment.getModuleType() != moduleType
                            || !Objects.equals(assignment.getRefId(), activity.getRefId())
                            || !Objects.equals(assignment.getVocabularyIds(), activity.getVocabularyIds());
                    assignment.setModuleType(moduleType);
                    assignment.setRefId(activity.getRefId());
                    assignment.setAvailableFrom(availableFrom);
                    assignment.setDeadlineAt(resolvedDeadlineAt);
                    if (contentChanged) {
                        fixWords(assignment, activity);
                        assignment.setContentUpdatedAt(LocalDateTime.now());
                    }
                }
                assignmentRepository.save(assignment);
            }
        }

        week.setStatus(CourseWeekStatus.PUBLISHED);
        week.setPublishedAt(LocalDateTime.now());
        CourseWeek savedWeek = courseWeekRepository.save(week);
        if (firstPublish) {
            notifyStudents(course, savedWeek);
        }

        return courseWeekService.mapToResponse(savedWeek);
    }

    /** A vocabulary assignment keeps the words picked in the plan, or a snapshot of the topic's playable words. */
    private void fixWords(Assignment assignment, CourseWeekActivity activity) {
        if (assignment.getModuleType() != ModuleType.VOCABULARY) {
            assignment.setVocabularyIds(null);
        } else if (activity.getVocabularyIds() != null && !activity.getVocabularyIds().isEmpty()) {
            assignment.setVocabularyIds(activity.getVocabularyIds());
        } else {
            vocabularyAssignmentService.fixWords(assignment);
        }
    }

    /** First publish only: students who can open the course hear about the new week (sent after commit). */
    private void notifyStudents(Course course, CourseWeek week) {
        List<CourseStudent> students = courseStudentRepository.findByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE);
        Set<Long> attending = planAccessService.canAttend(
                students.stream().map(cs -> cs.getStudent().getId()).toList(), course.getRequiredPlan());
        for (CourseStudent cs : students) {
            Long studentId = cs.getStudent().getId();
            if (!attending.contains(studentId)) continue;
            notificationOutboxService.enqueue(studentId, NotificationType.ASSIGNMENT,
                    "Kế hoạch tuần " + week.getWeekNumber(),
                    course.getName() + ": " + week.getTitle(),
                    "course-week-published:" + week.getId() + ":" + studentId,
                    NotificationOutboxService.target("COURSE_WEEK", "courseId", course.getId(), "weekId", week.getId()));
        }
    }

    private ModuleType mapActivityTypeToModuleType(CourseActivityType type) {
        return switch (type) {
            case VOCABULARY -> ModuleType.VOCABULARY;
            case GRAMMAR -> ModuleType.GRAMMAR;
            case READING -> ModuleType.READING;
            case LISTENING -> ModuleType.LISTENING;
            case SPEAKING -> ModuleType.SPEAKING;
            case PRONUNCIATION -> ModuleType.PRONUNCIATION;
            default -> throw ErrorCode.WEEK_ACTIVITY_INVALID.toException();
        };
    }
}

