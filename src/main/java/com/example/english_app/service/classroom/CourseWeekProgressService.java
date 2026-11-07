package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseWeekProgressResponse;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.classroom.CourseWeek;
import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.CourseWeekRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CourseWeekProgressService {

    private final CourseRepository courseRepository;
    private final CourseWeekRepository courseWeekRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final CourseAccessService courseAccessService;

    @Transactional(readOnly = true)
    public CourseWeekProgressResponse getWeekProgress(Long courseId, Long weekId, Long actorId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireCourseViewer(actorId, course);

        CourseWeek week = courseWeekRepository.findById(weekId)
                .orElseThrow(() -> ErrorCode.COURSE_WEEK_NOT_FOUND.toException());
        if (!week.getCourse().getId().equals(courseId)) {
            throw ErrorCode.COURSE_WEEK_NOT_FOUND.toException();
        }

        List<CourseWeekActivity> activities = courseWeekActivityRepository.findByWeekIdOrderByDayOfWeekAscSortOrderAsc(weekId);
        List<CourseStudent> activeStudents = courseStudentRepository.findWithStudentByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE);

        List<CourseWeekProgressResponse.StudentActivityProgress> studentProgressList = new ArrayList<>();

        for (CourseStudent enrollment : activeStudents) {
            User student = enrollment.getStudent();
            List<CourseWeekProgressResponse.ActivityStatusItem> activityStatusItems = new ArrayList<>();

            for (CourseWeekActivity activity : activities) {
                Assignment assignment = activity.getAssignment();
                boolean submitted = false;
                Boolean late = false;
                BigDecimal score = null;
                LocalDateTime submittedAt = null;

                if (assignment != null) {
                    Optional<AssignmentSubmission> submissionOpt = assignmentSubmissionRepository
                            .findByAssignmentIdAndStudentId(assignment.getId(), student.getId());
                    if (submissionOpt.isPresent()) {
                        AssignmentSubmission sub = submissionOpt.get();
                        submitted = true;
                        submittedAt = sub.getSubmittedAt();
                        if (assignment.getDeadlineAt() != null && submittedAt != null) {
                            late = submittedAt.isAfter(assignment.getDeadlineAt());
                        }
                        score = sub.getScore();
                    }
                }

                activityStatusItems.add(CourseWeekProgressResponse.ActivityStatusItem.builder()
                        .activityId(activity.getId())
                        .assignmentId(assignment != null ? assignment.getId() : null)
                        .activityTitle(activity.getTitle())
                        .submitted(submitted)
                        .late(late)
                        .score(score)
                        .submittedAt(submittedAt)
                        .build());
            }

            studentProgressList.add(CourseWeekProgressResponse.StudentActivityProgress.builder()
                    .studentId(student.getId())
                    .studentName(student.getFullName())
                    .studentEmail(student.getEmail())
                    .activities(activityStatusItems)
                    .build());
        }

        return CourseWeekProgressResponse.builder()
                .weekId(week.getId())
                .weekNumber(week.getWeekNumber())
                .studentProgressList(studentProgressList)
                .build();
    }
}

