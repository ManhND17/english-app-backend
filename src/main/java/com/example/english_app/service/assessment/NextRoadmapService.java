package com.example.english_app.service.assessment;

import com.example.english_app.dto.request.NextRoadmapRequest;
import com.example.english_app.dto.response.RoadmapGenerationStatusResponse;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RoadmapGenerationStatus;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.onboarding.OnboardingLifecycleService;
import com.example.english_app.service.onboarding.RoadmapJobService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The student confirms the suggested next roadmap of a report, possibly changing the target, the daily minutes and
 * the focus skills (spec §6.2, Q5). Updates the goal survey, then queues a new roadmap version that starts at the
 * level reached in the test, aims at the chosen target, puts weak skills' modules at their own level and skips
 * exercises already done. One report makes at most one roadmap.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class NextRoadmapService {

    private final CourseAssessmentRepository assessmentRepository;
    private final OnboardingRepository onboardingRepository;
    private final RoadmapJobService roadmapJobService;
    private final OnboardingLifecycleService onboardingLifecycleService;
    private final ObjectMapper objectMapper;

    public RoadmapGenerationStatusResponse create(Long studentId, Long reportId, NextRoadmapRequest request) {
        CourseAssessment report = assessmentRepository.findByIdForUpdate(reportId)
                .filter(found -> found.getStudentId().equals(studentId))
                .orElseThrow(() -> ErrorCode.FINAL_REPORT_NOT_FOUND.toException());
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId)
                .orElseThrow(() -> ErrorCode.FINAL_REPORT_NOT_FOUND.toException());
        // Used already, or the student's roadmap has moved on since this report (e.g. placement retaken).
        if (report.getNextRoadmapVersion() != null
                || !report.getRoadmapVersion().equals(onboarding.getRoadmapGenerationVersion())) {
            throw ErrorCode.FINAL_REPORT_ALREADY_USED.toException();
        }
        if (onboarding.getRoadmapStatus() == RoadmapGenerationStatus.PENDING
                || onboarding.getRoadmapStatus() == RoadmapGenerationStatus.PROCESSING) {
            throw ErrorCode.FINAL_TEST_NOT_ELIGIBLE.toException(Map.of("reason", "ROADMAP_GENERATING"));
        }

        JsonNode recommendation = read(report.getRecommendation());
        CefrLevel reached = report.getCefrAfter();
        CefrLevel target = request != null && request.targetCefr() != null ? request.targetCefr()
                : recommendation.hasNonNull("targetCefr") ? CefrLevel.valueOf(recommendation.get("targetCefr").asText())
                : reached;
        if (target.ordinal() < reached.ordinal()) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Mục tiêu không được thấp hơn trình độ hiện tại (" + reached + ")");
        }
        List<String> focusSkills = request != null && request.focusSkills() != null
                ? request.focusSkills().stream().map(LearnerSkill::name).distinct().toList()
                : texts(recommendation.path("focusSkills"));
        Integer dailyMinutes = request != null && request.dailyStudyMinutes() != null ? request.dailyStudyMinutes()
                : recommendation.hasNonNull("dailyStudyMinutes") ? recommendation.get("dailyStudyMinutes").asInt()
                : null;

        onboarding.setGoalSurveyJson(updatedSurvey(onboarding.getGoalSurveyJson(), focusSkills, dailyMinutes));
        roadmapJobService.requestNewVersion(onboarding, studentId, reached, target, skillLevels(report));

        report.setNextRoadmapVersion(onboarding.getRoadmapGenerationVersion());
        assessmentRepository.save(report);
        return onboardingLifecycleService.getRoadmapGenerationStatus(studentId);
    }

    /** The goal survey with the new focus skills and daily minutes; everything else the student answered stays. */
    private String updatedSurvey(String surveyJson, List<String> focusSkills, Integer dailyMinutes) {
        JsonNode parsed = surveyJson == null ? null : read(surveyJson);
        ObjectNode survey = parsed instanceof ObjectNode object ? object : objectMapper.createObjectNode();
        ArrayNode focus = survey.putArray("focusSkills");
        focusSkills.forEach(focus::add);
        if (dailyMinutes != null) {
            survey.put("dailyStudyMinutes", dailyMinutes);
        }
        return survey.toString();
    }

    /** CEFR per tested skill, for skill modules below the overall level; null for a report without a test. */
    private String skillLevels(CourseAssessment report) {
        ObjectNode levels = objectMapper.createObjectNode();
        read(report.getSkills()).path("items").forEach(item -> {
            if (item.path("inTest").asBoolean() && item.hasNonNull("cefrAfter")) {
                levels.put(item.get("skill").asText(), item.get("cefrAfter").asText());
            }
        });
        return levels.isEmpty() ? null : levels.toString();
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid JSON", e);
        }
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(node -> values.add(node.asText()));
        return values;
    }
}
