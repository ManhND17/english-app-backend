package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentSubmission;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourseReviewStatsService {

    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> aggregatePeriodStats(Long courseId, Long studentId, LocalDate periodStart, LocalDate periodEnd) {
        List<Assignment> allAssignments = assignmentRepository.findAllByCourseId(courseId);

        // Filter assignments that fall within the period
        List<Assignment> periodAssignments = allAssignments.stream()
                .filter(a -> isAssignmentInPeriod(a, periodStart, periodEnd))
                .toList();

        Set<Long> periodAssignmentIds = periodAssignments.stream()
                .map(Assignment::getId)
                .collect(Collectors.toSet());

        List<AssignmentSubmission> allSubmissions = assignmentSubmissionRepository
                .findByAssignmentCourseIdAndStudentId(courseId, studentId);

        List<AssignmentSubmission> periodSubmissions = allSubmissions.stream()
                .filter(s -> s.getAssignment() != null && periodAssignmentIds.contains(s.getAssignment().getId()))
                .toList();

        int totalAssignments = periodAssignments.size();
        int submittedCount = periodSubmissions.size();
        int missingCount = Math.max(0, totalAssignments - submittedCount);

        long lateCount = periodSubmissions.stream()
                .filter(s -> Boolean.TRUE.equals(s.getLate()) || s.getStatus() == AssignmentSubmissionStatus.LATE)
                .count();

        // Distinct study days
        Set<LocalDate> activeDays = periodSubmissions.stream()
                .filter(s -> s.getSubmittedAt() != null)
                .map(s -> s.getSubmittedAt().toLocalDate())
                .collect(Collectors.toSet());

        // Average score overall
        List<BigDecimal> validScores = periodSubmissions.stream()
                .map(AssignmentSubmission::getScore)
                .filter(Objects::nonNull)
                .toList();

        BigDecimal averageScore = null;
        if (!validScores.isEmpty()) {
            BigDecimal sum = validScores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            averageScore = sum.divide(BigDecimal.valueOf(validScores.size()), 1, RoundingMode.HALF_UP);
        }

        // Skill averages breakdown
        Map<String, List<BigDecimal>> scoresBySkill = new HashMap<>();
        for (AssignmentSubmission sub : periodSubmissions) {
            if (sub.getScore() != null && sub.getAssignment() != null && sub.getAssignment().getModuleType() != null) {
                String skill = sub.getAssignment().getModuleType().name();
                scoresBySkill.computeIfAbsent(skill, k -> new ArrayList<>()).add(sub.getScore());
            }
        }

        Map<String, Double> skillAverages = new LinkedHashMap<>();
        for (Map.Entry<String, List<BigDecimal>> entry : scoresBySkill.entrySet()) {
            List<BigDecimal> scores = entry.getValue();
            if (!scores.isEmpty()) {
                BigDecimal sum = scores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                double avg = sum.divide(BigDecimal.valueOf(scores.size()), 1, RoundingMode.HALF_UP).doubleValue();
                skillAverages.put(entry.getKey(), avg);
            }
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("totalAssignments", totalAssignments);
        snapshot.put("submittedCount", submittedCount);
        snapshot.put("lateCount", (int) lateCount);
        snapshot.put("missingCount", missingCount);
        snapshot.put("averageScore", averageScore != null ? averageScore.doubleValue() : null);
        snapshot.put("skillAverages", skillAverages);
        snapshot.put("activeDays", activeDays.size());

        return snapshot;
    }

    private boolean isAssignmentInPeriod(Assignment a, LocalDate start, LocalDate end) {
        if (a.getAvailableFrom() != null) {
            LocalDate d = a.getAvailableFrom().toLocalDate();
            return !d.isBefore(start) && !d.isAfter(end);
        }
        if (a.getDeadlineAt() != null) {
            LocalDate d = a.getDeadlineAt().toLocalDate();
            return !d.isBefore(start) && !d.isAfter(end);
        }
        if (a.getCreatedAt() != null) {
            LocalDate d = a.getCreatedAt().toLocalDate();
            return !d.isBefore(start) && !d.isAfter(end);
        }
        return false;
    }
}
