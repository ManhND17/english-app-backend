package com.example.english_app.service.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.assessment.ReportMetricsCollector.Level;
import com.example.english_app.service.assessment.ReportMetricsCollector.ReportMetrics;
import com.example.english_app.service.assessment.RoadmapRecommender.Recommendation;
import com.example.english_app.service.assessment.StrengthWeaknessRanker.Ranking;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the end-of-roadmap report (final_assessment_design.md §4, §5): numbers per skill, strengths and weaknesses
 * chosen by rule, and the suggested next roadmap. The written feedback is added afterwards (status PENDING → READY).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class FinalAssessmentServiceImpl implements FinalAssessmentService {

    private final CourseAssessmentRepository assessmentRepository;
    private final OnboardingRepository onboardingRepository;
    private final ReportMetricsCollector metricsCollector;
    private final GoalSurveyParser goalSurveyParser;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    /** Fewer practice attempts than this are flagged "ít dữ liệu luyện tập" (plan B, D3). */
    @Value("${final-test.report.low-evidence:3}")
    private int lowEvidence = 3;

    @Override
    public CourseAssessment createPending(Long studentId, int roadmapVersion, Long sessionId, SessionScore score) {
        Map<LearnerSkill, Level> after = new EnumMap<>(LearnerSkill.class);
        for (Skill skill : Skill.values()) {
            after.put(LearnerSkill.valueOf(skill.name()), new Level(score.skillCefrs().get(skill), (int) score.score(skill)));
        }
        CourseAssessment report = save(studentId, roadmapVersion, sessionId, score.overall(), after, false);
        // Written after commit by FinalFeedbackService, so a slow or failing AI never holds up the submission.
        eventPublisher.publishEvent(new FinalFeedbackService.ReportCreated(report.getId()));
        return report;
    }

    @Override
    public CourseAssessment createSkipped(Long studentId, int roadmapVersion, CefrLevel currentLevel) {
        return save(studentId, roadmapVersion, null, currentLevel, Map.of(), true);
    }

    private CourseAssessment save(Long studentId, int roadmapVersion, Long sessionId, CefrLevel overall,
                                  Map<LearnerSkill, Level> after, boolean skipped) {
        LocalDateTime now = LocalDateTime.now();
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId).orElse(null);
        boolean placementSkipped = onboarding == null || Boolean.TRUE.equals(onboarding.getIsPlacementSkipped())
                || onboarding.getPlacementCefrLevel() == null;
        CefrLevel before = placementSkipped ? null : onboarding.getPlacementCefrLevel();

        ReportMetrics metrics = metricsCollector.collect(studentId, roadmapVersion, after, onboarding, now);
        Ranking ranking = skipped
                ? new Ranking(List.of(), List.of())
                : StrengthWeaknessRanker.rank(metrics.skills(), overall, placementSkipped);
        GoalSurveyParser.ParsedGoalSurvey survey = onboarding == null || onboarding.getGoalSurveyJson() == null
                ? null : goalSurveyParser.parse(onboarding.getGoalSurveyJson());
        Recommendation recommendation = RoadmapRecommender.recommend(
                skipped ? null : before,
                overall,
                ranking.weaknesses(),
                survey == null ? List.of() : survey.focusSkills(),
                survey == null ? null : survey.dailyStudyMinutes());

        return assessmentRepository.saveAndFlush(CourseAssessment.builder()
                .studentId(studentId)
                .roadmapVersion(roadmapVersion)
                .sessionId(sessionId)
                // A skipped test has no feedback to write, so its report is ready at once.
                .status(skipped ? CourseAssessmentStatus.READY : CourseAssessmentStatus.PENDING)
                .skipped(skipped)
                .placementSkipped(placementSkipped)
                .cefrBefore(before)
                .cefrAfter(overall)
                .skills(skillsJson(metrics, ranking))
                .recommendation(objectMapper.valueToTree(recommendation).toString())
                .completedAt(now)
                .build());
    }

    /** JSON of final_assessment_design.md §4.1, plus the chosen strengths and weaknesses. */
    private String skillsJson(ReportMetrics metrics, Ranking ranking) {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode items = root.putArray("items");
        for (SkillMetric metric : metrics.skills()) {
            ObjectNode item = items.addObject()
                    .put("skill", metric.skill().name())
                    .put("inTest", metric.inTest())
                    .put("evidence", metric.evidence())
                    .put("lowEvidence", metric.evidence() < lowEvidence);
            putIfPresent(item, "cefrBefore", metric.cefrBefore());
            putIfPresent(item, "cefrAfter", metric.cefrAfter());
            if (metric.scoreBefore() != null) item.put("scoreBefore", metric.scoreBefore());
            if (metric.scoreAfter() != null) item.put("scoreAfter", metric.scoreAfter());
            if (metric.levelGain() != null) item.put("levelGain", metric.levelGain());
            if (metric.practiceScore() != null) item.put("practiceScore", metric.practiceScore());
            ObjectNode detail = metrics.details().get(metric.skill());
            if (detail != null) item.set("detail", detail);
        }
        root.set("overview", objectMapper.valueToTree(metrics.overview()));
        ArrayNode strengths = root.putArray("strengths");
        ranking.strengths().forEach(skill -> strengths.add(skill.name()));
        ArrayNode weaknesses = root.putArray("weaknesses");
        ranking.weaknesses().forEach(skill -> weaknesses.add(skill.name()));
        return root.toString();
    }

    private static void putIfPresent(ObjectNode node, String field, CefrLevel level) {
        if (level != null) node.put(field, level.name());
    }
}
