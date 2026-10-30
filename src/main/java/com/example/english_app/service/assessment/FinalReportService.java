package com.example.english_app.service.assessment;

import com.example.english_app.dto.response.FinalAssessmentResponse;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.service.classroom.CourseAccessService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Reading end-of-roadmap reports: a student their own, a teacher those of students in their classes, an admin all. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FinalReportService {

    private final CourseAssessmentRepository assessmentRepository;
    private final CourseAccessService courseAccessService;
    private final ObjectMapper objectMapper;
    private final FinalFeedbackService feedbackService;

    /** A report still PENDING this long after it was saved lost its background job (e.g. a restart): write it now. */
    @Value("${final-test.feedback.stale-after:PT1M}")
    private Duration staleAfter = Duration.ofMinutes(1);

    public List<FinalAssessmentResponse> myReports(Long studentId) {
        return assessmentRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
                .map(this::recoverIfStuck)
                .map(this::toResponse)
                .toList();
    }

    /** Someone else's report answers 404, the same as a missing one. */
    public FinalAssessmentResponse myReport(Long studentId, Long reportId) {
        return assessmentRepository.findByIdAndStudentId(reportId, studentId)
                .map(this::recoverIfStuck)
                .map(this::toResponse)
                .orElseThrow(() -> ErrorCode.FINAL_REPORT_NOT_FOUND.toException());
    }

    /** Same access rule as the other per-student views: a teacher of an ACTIVE class of the student, or an admin. */
    public List<FinalAssessmentResponse> reportsForViewer(Long actorId, Long studentId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return myReports(studentId);
    }

    private CourseAssessment recoverIfStuck(CourseAssessment report) {
        boolean stuck = report.getStatus() == CourseAssessmentStatus.PENDING
                && report.getUpdatedAt() != null
                && report.getUpdatedAt().isBefore(LocalDateTime.now().minus(staleAfter));
        return stuck ? feedbackService.generate(report.getId()) : report;
    }

    FinalAssessmentResponse toResponse(CourseAssessment report) {
        JsonNode skills = read(report.getSkills());
        return FinalAssessmentResponse.builder()
                .id(report.getId())
                .roadmapVersion(report.getRoadmapVersion())
                .status(report.getStatus().name())
                .skipped(Boolean.TRUE.equals(report.getSkipped()))
                .placementSkipped(Boolean.TRUE.equals(report.getPlacementSkipped()))
                .cefrBefore(report.getCefrBefore() == null ? null : report.getCefrBefore().name())
                .cefrAfter(report.getCefrAfter().name())
                .skills(skills.path("items"))
                .overview(skills.path("overview"))
                .strengths(texts(skills.path("strengths")))
                .weaknesses(texts(skills.path("weaknesses")))
                .feedback(report.getFeedback() == null ? null : read(report.getFeedback()))
                .feedbackSource(report.getFeedbackSource() == null ? null : report.getFeedbackSource().name())
                .recommendation(read(report.getRecommendation()))
                .nextRoadmapVersion(report.getNextRoadmapVersion())
                .completedAt(report.getCompletedAt())
                .build();
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid JSON in course_assessments", e);
        }
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(node -> values.add(node.asText()));
        return values;
    }
}
