package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseReviewStatsServiceTest {

    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private AssignmentSubmissionRepository assignmentSubmissionRepository;

    @InjectMocks
    private CourseReviewStatsService courseReviewStatsService;

    @Test
    @DisplayName("aggregatePeriodStats: Computes accurate stats, averages, and skill breakdowns")
    void aggregatePeriodStats_computesCorrectly() {
        LocalDate start = LocalDate.of(2026, 11, 1);
        LocalDate end = LocalDate.of(2026, 11, 7);

        Assignment a1 = Assignment.builder()
                .id(1L)
                .moduleType(ModuleType.VOCABULARY)
                .availableFrom(start.atTime(8, 0))
                .build();

        Assignment a2 = Assignment.builder()
                .id(2L)
                .moduleType(ModuleType.SPEAKING)
                .availableFrom(start.plusDays(2).atTime(8, 0))
                .build();

        Assignment a3 = Assignment.builder()
                .id(3L)
                .moduleType(ModuleType.READING)
                .availableFrom(start.plusDays(4).atTime(8, 0))
                .build();

        when(assignmentRepository.findAllByCourseId(10L)).thenReturn(List.of(a1, a2, a3));

        AssignmentSubmission s1 = AssignmentSubmission.builder()
                .id(101L)
                .assignment(a1)
                .score(BigDecimal.valueOf(90.0))
                .submittedAt(start.atTime(19, 0))
                .late(false)
                .status(AssignmentSubmissionStatus.GRADED)
                .build();

        AssignmentSubmission s2 = AssignmentSubmission.builder()
                .id(102L)
                .assignment(a2)
                .score(BigDecimal.valueOf(80.0))
                .submittedAt(start.plusDays(3).atTime(22, 0))
                .late(true)
                .status(AssignmentSubmissionStatus.LATE)
                .build();

        when(assignmentSubmissionRepository.findByAssignmentCourseIdAndStudentId(10L, 20L))
                .thenReturn(List.of(s1, s2));

        Map<String, Object> stats = courseReviewStatsService.aggregatePeriodStats(10L, 20L, start, end);

        assertThat(stats.get("totalAssignments")).isEqualTo(3);
        assertThat(stats.get("submittedCount")).isEqualTo(2);
        assertThat(stats.get("missingCount")).isEqualTo(1);
        assertThat(stats.get("lateCount")).isEqualTo(1);
        assertThat(stats.get("averageScore")).isEqualTo(85.0);
        assertThat(stats.get("activeDays")).isEqualTo(2);

        @SuppressWarnings("unchecked")
        Map<String, Double> skillAverages = (Map<String, Double>) stats.get("skillAverages");
        assertThat(skillAverages.get("VOCABULARY")).isEqualTo(90.0);
        assertThat(skillAverages.get("SPEAKING")).isEqualTo(80.0);
    }
}
