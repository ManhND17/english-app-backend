package com.example.english_app.service.course;

import com.example.english_app.dto.response.course.AssignmentResponse;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.CourseSummary;
import com.example.english_app.mapper.CourseMapper;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.course.CourseStudentRepository;
import com.example.english_app.service.course.TeacherDashboardService.Scope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The "my courses" part of the teacher overview, in a fixed number of queries whatever the number of courses:
 * enrollments counted per course, all assignments at once and their submissions counted at once.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeacherCourseSummaryService {

    private final CourseStudentRepository courseStudentRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentService assignmentService;
    private final CourseMapper courseMapper;

    /** Each course with its enrollment counts and its assignments, newest first, with their submission stats. */
    public List<CourseSummary> courseSummaries(Scope scope) {
        if (scope.courseIds().isEmpty()) return List.of();
        Map<Long, Long> total = new HashMap<>();
        courseStudentRepository.countByCourseIds(scope.courseIds()).forEach(row -> total.put(row.courseId(), row.total()));
        Map<Long, Long> active = scope.activeEnrollments().stream()
                .collect(Collectors.groupingBy(cs -> cs.getCourse().getId(), Collectors.counting()));
        Map<Long, List<AssignmentResponse>> assignments = assignmentService
                .withSubmissionStats(assignmentRepository.findByCourseIdInOrderByIdDesc(scope.courseIds()), active)
                .stream()
                .collect(Collectors.groupingBy(AssignmentResponse::getCourseId));
        return scope.courses().stream().map(course -> {
            List<AssignmentResponse> courseAssignments = assignments.getOrDefault(course.getId(), List.of());
            long pending = courseAssignments.stream()
                    .mapToLong(a -> a.getSubmissionStats().getSubmittedCount() - a.getSubmissionStats().getGradedCount())
                    .sum();
            return new CourseSummary(courseMapper.toCourseResponse(course), total.getOrDefault(course.getId(), 0L),
                    active.getOrDefault(course.getId(), 0L), courseAssignments, pending);
        }).toList();
    }
}
