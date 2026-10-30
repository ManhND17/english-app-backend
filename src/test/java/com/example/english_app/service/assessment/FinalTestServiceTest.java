package com.example.english_app.service.assessment;

import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.assessment.FinalTestEligibilityResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.RoadmapGenerationStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.onboarding.PlacementTestService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinalTestServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private OnboardingRepository onboardingRepository;
    @Mock private LearningEventRepository learningEventRepository;
    @Mock private CourseAssessmentRepository courseAssessmentRepository;
    @Mock private PlacementTestSessionRepository sessionRepository;
    @Mock private LearnerProfileRepository learnerProfileRepository;
    @Mock private LearnerSkillStateRepository learnerSkillStateRepository;
    @Mock private PlacementTestService placementTestService;

    @InjectMocks
    private FinalTestService service;

    private User student;
    private StudentOnboarding onboarding;

    @BeforeEach
    void setUp() {
        student = User.builder().id(7L).email("student@example.test").build();
        onboarding = StudentOnboarding.builder()
                .student(student)
                .placementCefrLevel(CefrLevel.A2)
                .roadmapStatus(RoadmapGenerationStatus.READY)
                .roadmapGenerationVersion(2)
                .build();
    }

    @Test
    void eligibility_returnsNoPlacementWhenOnboardingMissing() {
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.empty());
        when(courseAssessmentRepository.findByStudentIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        FinalTestEligibilityResponse response = service.eligibility(7L);

        assertThat(response.isEligible()).isFalse();
        assertThat(response.getReason()).isEqualTo("NO_PLACEMENT");
        assertThat(response.getRoadmapVersion()).isNull();
        assertThat(response.getActiveSessionId()).isNull();
        assertThat(response.getLatestReportId()).isNull();
    }

    @Test
    void eligibility_returnsRoadmapGeneratingWhenRoadmapPendingOrProcessing() {
        onboarding.setRoadmapStatus(RoadmapGenerationStatus.PROCESSING);
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(courseAssessmentRepository.findByStudentIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        FinalTestEligibilityResponse response = service.eligibility(7L);

        assertThat(response.isEligible()).isFalse();
        assertThat(response.getReason()).isEqualTo("ROADMAP_GENERATING");
        assertThat(response.getRoadmapVersion()).isEqualTo(2);
    }

    @Test
    void eligibility_returnsRoadmapNotCompletedWhenCompletionEventMissing() {
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(false);
        when(courseAssessmentRepository.findByStudentIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

        FinalTestEligibilityResponse response = service.eligibility(7L);

        assertThat(response.isEligible()).isFalse();
        assertThat(response.getReason()).isEqualTo("ROADMAP_NOT_COMPLETED");
        assertThat(response.getRoadmapVersion()).isEqualTo(2);
    }

    @Test
    void eligibility_returnsAlreadyTakenAndLatestReportIdWhenReportExistsForVersion() {
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(true);
        when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(true);
        when(courseAssessmentRepository.findByStudentIdOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(CourseAssessment.builder().id(55L).build()));

        FinalTestEligibilityResponse response = service.eligibility(7L);

        assertThat(response.isEligible()).isFalse();
        assertThat(response.getReason()).isEqualTo("ALREADY_TAKEN");
        assertThat(response.getRoadmapVersion()).isEqualTo(2);
        assertThat(response.getLatestReportId()).isEqualTo(55L);
    }

    @Test
    void eligibility_returnsEligibleWithActiveNonExpiredSessionAndIgnoresExpiredSession() {
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(true);
        when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(false);
        when(courseAssessmentRepository.findByStudentIdOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(CourseAssessment.builder().id(31L).build()));

        PlacementTestSession activeSession = PlacementTestSession.builder()
                .id(901L)
                .student(student)
                .purpose(TestPurpose.FINAL)
                .roadmapVersion(2)
                .startedAt(LocalDateTime.now())
                .lastActivityAt(LocalDateTime.now())
                .isCompleted(false)
                .build();
        when(sessionRepository.findTopByStudentIdAndPurposeAndIsCompletedFalseOrderByStartedAtDesc(
                7L, TestPurpose.FINAL)).thenReturn(Optional.of(activeSession));

        FinalTestEligibilityResponse eligible = service.eligibility(7L);
        assertThat(eligible.isEligible()).isTrue();
        assertThat(eligible.getReason()).isNull();
        assertThat(eligible.getRoadmapVersion()).isEqualTo(2);
        assertThat(eligible.getActiveSessionId()).isEqualTo(901L);
        assertThat(eligible.getLatestReportId()).isEqualTo(31L);

        activeSession.setLastActivityAt(LocalDateTime.now().minusHours(2));
        FinalTestEligibilityResponse expiredIgnored = service.eligibility(7L);
        assertThat(expiredIgnored.isEligible()).isTrue();
        assertThat(expiredIgnored.getActiveSessionId()).isNull();
    }

    @Test
    void start_throws5101WithReasonWhenRoadmapNotCompleted() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(student));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(false);

        assertThatThrownBy(() -> service.start(7L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appEx = (AppException) ex;
                    assertThat(appEx.getErrorCode()).isEqualTo(ErrorCode.FINAL_TEST_NOT_ELIGIBLE);
                    assertThat(appEx.getData()).isEqualTo(Map.of("reason", "ROADMAP_NOT_COMPLETED"));
                });
    }

    @Test
    void start_throws5102WhenAlreadyTakenForCurrentVersion() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(student));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(true);
        when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(true);

        assertThatThrownBy(() -> service.start(7L))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.FINAL_TEST_ALREADY_TAKEN));
    }

    @Test
    void start_resumesActiveNonExpiredSessionWithoutOpeningNewOne() {
        mockEligibleForStart();
        PlacementTestSession active = PlacementTestSession.builder()
                .id(400L)
                .student(student)
                .purpose(TestPurpose.FINAL)
                .roadmapVersion(2)
                .startedAt(LocalDateTime.now())
                .lastActivityAt(LocalDateTime.now())
                .isCompleted(false)
                .build();
        PlacementQuestionResponse resumedQuestion = PlacementQuestionResponse.builder()
                .sessionId(400L)
                .questionId(12L)
                .totalQuestions(25)
                .build();
        when(sessionRepository.findActiveByStudentIdAndPurposeForUpdate(7L, TestPurpose.FINAL))
                .thenReturn(Optional.of(active));
        when(placementTestService.getNextQuestion(400L, 7L, TestPurpose.FINAL)).thenReturn(resumedQuestion);

        PlacementQuestionResponse response = service.start(7L);

        assertThat(response).isSameAs(resumedQuestion);
        verify(placementTestService, never()).openSession(any(), any(), any(), any());
    }

    @Test
    void start_closesExpiredSessionWithSaveAndFlushAndOpensNewSessionWithLearnerStartLevels() {
        mockEligibleForStart();
        PlacementTestSession expired = PlacementTestSession.builder()
                .id(399L)
                .student(student)
                .purpose(TestPurpose.FINAL)
                .roadmapVersion(2)
                .startedAt(LocalDateTime.now().minusHours(3))
                .lastActivityAt(LocalDateTime.now().minusHours(2))
                .currentQuestionId(88L)
                .isCompleted(false)
                .build();
        when(sessionRepository.findActiveByStudentIdAndPurposeForUpdate(7L, TestPurpose.FINAL))
                .thenReturn(Optional.of(expired));

        when(learnerProfileRepository.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder()
                .studentId(7L)
                .cefrLevel(CefrLevel.B1)
                .build()));
        when(learnerSkillStateRepository.findByStudentIdOrderBySkillAsc(7L)).thenReturn(List.of(
                LearnerSkillState.builder().skill(LearnerSkill.VOCABULARY).cefrLevel(CefrLevel.B2).build(),
                LearnerSkillState.builder().skill(LearnerSkill.LISTENING).cefrLevel(CefrLevel.A2).build(),
                LearnerSkillState.builder().skill(LearnerSkill.SPEAKING).cefrLevel(CefrLevel.C1).build()));

        PlacementTestSession opened = PlacementTestSession.builder()
                .id(401L)
                .student(student)
                .purpose(TestPurpose.FINAL)
                .roadmapVersion(2)
                .build();
        when(placementTestService.openSession(eq(student), eq(TestPurpose.FINAL), eq(2), any()))
                .thenReturn(opened);
        PlacementQuestionResponse firstQuestion = PlacementQuestionResponse.builder()
                .sessionId(401L)
                .totalQuestions(25)
                .build();
        when(placementTestService.getNextQuestion(401L, 7L, TestPurpose.FINAL)).thenReturn(firstQuestion);

        PlacementQuestionResponse response = service.start(7L);

        assertThat(response).isSameAs(firstQuestion);
        assertThat(expired.getIsCompleted()).isTrue();
        assertThat(expired.getCurrentQuestionId()).isNull();

        InOrder order = inOrder(sessionRepository, placementTestService);
        order.verify(sessionRepository).saveAndFlush(expired);
        order.verify(placementTestService).ensureQuestionBankCapacity(TestPurpose.FINAL);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<Skill, CefrLevel>> levelsCaptor = ArgumentCaptor.forClass(Map.class);
        order.verify(placementTestService).openSession(eq(student), eq(TestPurpose.FINAL), eq(2), levelsCaptor.capture());
        assertThat(levelsCaptor.getValue()).containsExactlyInAnyOrderEntriesOf(Map.of(
                Skill.VOCABULARY, CefrLevel.B2,
                Skill.LISTENING, CefrLevel.A2,
                Skill.GRAMMAR, CefrLevel.B1,
                Skill.READING, CefrLevel.B1,
                Skill.PRONUNCIATION, CefrLevel.B1));
    }

    @Test
    void resolveStartLevels_fallsBackToA2WhenProfileAndSkillStatesMissing() {
        when(learnerProfileRepository.findById(7L)).thenReturn(Optional.empty());
        when(learnerSkillStateRepository.findByStudentIdOrderBySkillAsc(7L)).thenReturn(List.of());

        Map<Skill, CefrLevel> levels = service.resolveStartLevels(7L);

        assertThat(levels).hasSize(5);
        assertThat(levels.values()).containsOnly(CefrLevel.A2);
    }

    private void mockEligibleForStart() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(student));
        when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
        when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(true);
        when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(false);
    }
}

