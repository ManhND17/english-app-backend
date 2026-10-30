package com.example.english_app.service.assessment;

import com.example.english_app.dto.request.NextRoadmapRequest;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RoadmapGenerationStatus;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.service.onboarding.OnboardingLifecycleService;
import com.example.english_app.service.onboarding.RoadmapJobService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NextRoadmapServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock private CourseAssessmentRepository assessmentRepository;
    @Mock private OnboardingRepository onboardingRepository;
    @Mock private RoadmapJobService roadmapJobService;
    @Mock private OnboardingLifecycleService onboardingLifecycleService;

    private NextRoadmapService service;
    private CourseAssessment report;
    private StudentOnboarding onboarding;

    @BeforeEach
    void setUp() {
        service = new NextRoadmapService(assessmentRepository, onboardingRepository, roadmapJobService,
                onboardingLifecycleService, objectMapper);
        report = CourseAssessment.builder()
                .id(5L).studentId(7L).roadmapVersion(2)
                .status(CourseAssessmentStatus.READY)
                .cefrBefore(CefrLevel.A2).cefrAfter(CefrLevel.B1)
                .skills("""
                        {"items":[{"skill":"READING","inTest":true,"cefrAfter":"B1"},
                                  {"skill":"LISTENING","inTest":true,"cefrAfter":"A2"},
                                  {"skill":"SPEAKING","inTest":false,"cefrAfter":"A2"}]}""")
                .recommendation("""
                        {"rule":"LEVEL_UP","targetCefr":"B2","focusSkills":["LISTENING","SPEAKING"],"dailyStudyMinutes":20}""")
                .completedAt(LocalDateTime.now())
                .build();
        onboarding = new StudentOnboarding();
        onboarding.setRoadmapGenerationVersion(2);
        onboarding.setRoadmapStatus(RoadmapGenerationStatus.READY);
        onboarding.setGoalSurveyJson("{\"learningGoal\":\"WORK\",\"focusSkills\":[\"READING\"],\"dailyStudyMinutes\":15}");
        when(assessmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(report));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        doAnswer(call -> {
            onboarding.setRoadmapGenerationVersion(3);
            return null;
        }).when(roadmapJobService).requestNewVersion(any(), anyLong(), any(), any(), any());
    }

    @Test
    void theSuggestionMakesARoadmapFromTheLevelReached() throws Exception {
        service.create(7L, 5L, null);

        ArgumentCaptor<String> levels = ArgumentCaptor.forClass(String.class);
        verify(roadmapJobService).requestNewVersion(eq(onboarding), eq(7L), eq(CefrLevel.B1), eq(CefrLevel.B2),
                levels.capture());
        // Only tested skills get their own level; speaking is not in the test.
        assertThat(objectMapper.readTree(levels.getValue()))
                .isEqualTo(objectMapper.readTree("{\"READING\":\"B1\",\"LISTENING\":\"A2\"}"));
        JsonNode survey = objectMapper.readTree(onboarding.getGoalSurveyJson());
        assertThat(survey.path("learningGoal").asText()).isEqualTo("WORK");
        assertThat(survey.path("focusSkills").toString()).isEqualTo("[\"LISTENING\",\"SPEAKING\"]");
        assertThat(survey.path("dailyStudyMinutes").asInt()).isEqualTo(20);
        assertThat(report.getNextRoadmapVersion()).isEqualTo(3);
    }

    @Test
    void theStudentsChoicesReplaceTheSuggestion() throws Exception {
        service.create(7L, 5L, new NextRoadmapRequest(CefrLevel.C1, 30, List.of(LearnerSkill.GRAMMAR)));

        verify(roadmapJobService).requestNewVersion(eq(onboarding), eq(7L), eq(CefrLevel.B1), eq(CefrLevel.C1), any());
        JsonNode survey = objectMapper.readTree(onboarding.getGoalSurveyJson());
        assertThat(survey.path("focusSkills").toString()).isEqualTo("[\"GRAMMAR\"]");
        assertThat(survey.path("dailyStudyMinutes").asInt()).isEqualTo(30);
    }

    @Test
    void aTargetBelowTheLevelReachedIsRefused() {
        assertThatThrownBy(() -> service.create(7L, 5L, new NextRoadmapRequest(CefrLevel.A2, null, null)))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
        verify(roadmapJobService, never()).requestNewVersion(any(), anyLong(), any(), any(), any());
    }

    @Test
    void aReportMakesOnlyOneRoadmap() {
        report.setNextRoadmapVersion(3);

        assertThatThrownBy(() -> service.create(7L, 5L, null))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FINAL_REPORT_ALREADY_USED));
    }

    @Test
    void aReportOfAnOlderRoadmapCannotBeUsed() {
        onboarding.setRoadmapGenerationVersion(4);

        assertThatThrownBy(() -> service.create(7L, 5L, null))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FINAL_REPORT_ALREADY_USED));
    }

    @Test
    void someoneElsesReportIsNotFound() {
        assertThatThrownBy(() -> service.create(8L, 5L, null))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FINAL_REPORT_NOT_FOUND));
    }
}
