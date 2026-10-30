package com.example.english_app.service.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.assessment.ReportMetricsCollector.Overview;
import com.example.english_app.service.assessment.ReportMetricsCollector.ReportMetrics;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.english_app.entity.enums.CefrLevel.A2;
import static com.example.english_app.entity.enums.CefrLevel.B1;
import static com.example.english_app.entity.enums.CefrLevel.B2;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinalAssessmentServiceImplTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Mock private CourseAssessmentRepository assessmentRepository;
    @Mock private OnboardingRepository onboardingRepository;
    @Mock private ReportMetricsCollector metricsCollector;
    @Mock private GoalSurveyParser goalSurveyParser;
    @Mock private ApplicationEventPublisher eventPublisher;

    private FinalAssessmentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FinalAssessmentServiceImpl(assessmentRepository, onboardingRepository, metricsCollector,
                goalSurveyParser, objectMapper, eventPublisher);
        when(assessmentRepository.saveAndFlush(any())).thenAnswer(saved -> saved.getArgument(0));
        when(goalSurveyParser.parse(any())).thenReturn(
                new GoalSurveyParser.ParsedGoalSurvey(null, List.of(), List.of(LearnerSkill.SPEAKING), 20));
        when(metricsCollector.collect(anyLong(), anyInt(), anyMap(), any(), any())).thenReturn(new ReportMetrics(
                List.of(
                        new SkillMetric(LearnerSkill.VOCABULARY, true, A2, B2, 40, 80, 75, 12),
                        new SkillMetric(LearnerSkill.GRAMMAR, true, A2, B1, 42, 60, 55, 4),
                        new SkillMetric(LearnerSkill.READING, true, A2, B1, 45, 62, 70, 6),
                        new SkillMetric(LearnerSkill.LISTENING, true, A2, A2, 40, 44, 50, 2),
                        new SkillMetric(LearnerSkill.PRONUNCIATION, true, A2, B1, 50, 58, 60, 8),
                        new SkillMetric(LearnerSkill.SPEAKING, false, null, A2, null, 48, 48, 3)),
                Map.of(),
                new Overview(8, 1240, 41, 156)));
    }

    @Test
    void aSubmittedTestGivesAPendingReportWithRankingAndRecommendation() throws Exception {
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(placedAt(A2)));

        CourseAssessment report = service.createPending(7L, 2, 99L, score(B1));

        assertThat(report.getStatus()).isEqualTo(CourseAssessmentStatus.PENDING);
        assertThat(report.getCefrBefore()).isEqualTo(A2);
        assertThat(report.getCefrAfter()).isEqualTo(B1);
        assertThat(report.getPlacementSkipped()).isFalse();
        assertThat(report.getSessionId()).isEqualTo(99L);
        verify(eventPublisher).publishEvent(new FinalFeedbackService.ReportCreated(report.getId()));

        JsonNode skills = objectMapper.readTree(report.getSkills());
        assertThat(skills.path("items")).hasSize(6);
        assertThat(skills.path("items").get(3).path("lowEvidence").asBoolean()).isTrue();
        assertThat(skills.path("items").get(0).path("levelGain").asInt()).isEqualTo(2);
        assertThat(skills.path("overview").path("studyMinutes").asLong()).isEqualTo(1240);
        // GRAMMAR and PRONUNCIATION tie on level and gain; the higher test score (60 vs 58) is the strength.
        assertThat(skills.path("strengths").toString()).isEqualTo("[\"VOCABULARY\",\"READING\",\"GRAMMAR\"]");
        assertThat(skills.path("weaknesses").toString()).isEqualTo("[\"LISTENING\",\"PRONUNCIATION\"]");

        JsonNode recommendation = objectMapper.readTree(report.getRecommendation());
        assertThat(recommendation.path("rule").asText()).isEqualTo("LEVEL_UP");
        assertThat(recommendation.path("targetCefr").asText()).isEqualTo("B2");
        assertThat(recommendation.path("focusSkills").toString()).isEqualTo("[\"LISTENING\",\"PRONUNCIATION\",\"SPEAKING\"]");
        assertThat(recommendation.path("dailyStudyMinutes").asInt()).isEqualTo(20);
    }

    @Test
    void aSkippedPlacementHasNoBefore() {
        StudentOnboarding skipped = placedAt(CefrLevel.A1);
        skipped.setIsPlacementSkipped(true);
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(skipped));

        CourseAssessment report = service.createPending(7L, 1, 99L, score(B1));

        assertThat(report.getPlacementSkipped()).isTrue();
        assertThat(report.getCefrBefore()).isNull();
    }

    @Test
    void aSkippedTestIsReadyWithoutRanking() throws Exception {
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(placedAt(A2)));

        CourseAssessment report = service.createSkipped(7L, 2, B1);

        assertThat(report.getStatus()).isEqualTo(CourseAssessmentStatus.READY);
        assertThat(report.getSkipped()).isTrue();
        assertThat(report.getSessionId()).isNull();
        JsonNode skills = objectMapper.readTree(report.getSkills());
        assertThat(skills.path("strengths")).isEmpty();
        assertThat(skills.path("weaknesses")).isEmpty();
    }

    private static StudentOnboarding placedAt(CefrLevel level) {
        StudentOnboarding onboarding = new StudentOnboarding();
        onboarding.setPlacementCefrLevel(level);
        onboarding.setIsPlacementSkipped(false);
        onboarding.setGoalSurveyJson("{}");
        return onboarding;
    }

    private static SessionScore score(CefrLevel overall) {
        return new SessionScore(overall,
                Map.of(Skill.VOCABULARY, B2, Skill.GRAMMAR, B1, Skill.READING, B1, Skill.LISTENING, A2,
                        Skill.PRONUNCIATION, B1),
                SkillScores.builder().vocab((short) 80).grammar((short) 60).reading((short) 62)
                        .listening((short) 44).pronunciation((short) 58).build());
    }
}
