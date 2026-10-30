package com.example.english_app.service.assessment;

import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.request.adaptive.LearningEventRequest;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.assessment.FinalTestCompleteResponse;
import com.example.english_app.dto.response.assessment.FinalTestEligibilityResponse;
import com.example.english_app.dto.response.assessment.FinalTestSkipResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.RoadmapGenerationStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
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
import com.example.english_app.service.adaptive.event.LearningEventOutboxService;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinalTestServiceTest {

        @Mock
        private UserRepository userRepository;
        @Mock
        private OnboardingRepository onboardingRepository;
        @Mock
        private LearningEventRepository learningEventRepository;
        @Mock
        private CourseAssessmentRepository courseAssessmentRepository;
        @Mock
        private PlacementTestSessionRepository sessionRepository;
        @Mock
        private LearnerProfileRepository learnerProfileRepository;
        @Mock
        private LearnerSkillStateRepository learnerSkillStateRepository;
        @Mock
        private CatSessionService catSessionService;
        @Mock
        private FinalAssessmentService finalAssessmentService;
        @Mock
        private LearningEventOutboxService learningEventOutboxService;

        private FinalTestService service;
        private User student;
        private StudentOnboarding onboarding;

        @BeforeEach
        void setUp() {
                service = new FinalTestService(
                                userRepository,
                                onboardingRepository,
                                learningEventRepository,
                                courseAssessmentRepository,
                                sessionRepository,
                                learnerProfileRepository,
                                learnerSkillStateRepository,
                                catSessionService,
                                finalAssessmentService,
                                learningEventOutboxService,
                                new ObjectMapper());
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
                                        assertThat(appEx.getData())
                                                        .isEqualTo(Map.of("reason", "ROADMAP_NOT_COMPLETED"));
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
                when(catSessionService.getNextQuestion(400L, 7L, TestPurpose.FINAL)).thenReturn(resumedQuestion);

                PlacementQuestionResponse response = service.start(7L);

                assertThat(response).isSameAs(resumedQuestion);
                verify(catSessionService, never()).openSession(any(), any(), any(), any());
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
                                LearnerSkillState.builder().skill(LearnerSkill.VOCABULARY).cefrLevel(CefrLevel.B2)
                                                .build(),
                                LearnerSkillState.builder().skill(LearnerSkill.LISTENING).cefrLevel(CefrLevel.A2)
                                                .build(),
                                LearnerSkillState.builder().skill(LearnerSkill.SPEAKING).cefrLevel(CefrLevel.C1)
                                                .build()));

                PlacementTestSession opened = PlacementTestSession.builder()
                                .id(401L)
                                .student(student)
                                .purpose(TestPurpose.FINAL)
                                .roadmapVersion(2)
                                .build();
                when(catSessionService.openSession(eq(student), eq(TestPurpose.FINAL), eq(2), any()))
                                .thenReturn(opened);
                PlacementQuestionResponse firstQuestion = PlacementQuestionResponse.builder()
                                .sessionId(401L)
                                .totalQuestions(25)
                                .build();
                when(catSessionService.getNextQuestion(401L, 7L, TestPurpose.FINAL)).thenReturn(firstQuestion);

                PlacementQuestionResponse response = service.start(7L);

                assertThat(response).isSameAs(firstQuestion);
                assertThat(expired.getIsCompleted()).isTrue();
                assertThat(expired.getCurrentQuestionId()).isNull();

                InOrder order = inOrder(sessionRepository, catSessionService);
                order.verify(sessionRepository).saveAndFlush(expired);
                order.verify(catSessionService).ensureQuestionBankCapacity(TestPurpose.FINAL);

                @SuppressWarnings("unchecked")
                ArgumentCaptor<Map<Skill, CefrLevel>> levelsCaptor = ArgumentCaptor.forClass(Map.class);
                order.verify(catSessionService).openSession(eq(student), eq(TestPurpose.FINAL), eq(2),
                                levelsCaptor.capture());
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

        @Test
        void nextQuestionAndSubmitAnswer_delegateToCatSessionServiceForFinalPurpose() {
                PlacementQuestionResponse next = PlacementQuestionResponse.builder().sessionId(500L).questionId(11L)
                                .build();
                when(catSessionService.getNextQuestion(500L, 7L, TestPurpose.FINAL)).thenReturn(next);
                assertThat(service.nextQuestion(500L, 7L)).isSameAs(next);

                PlacementAnswerRequest request = PlacementAnswerRequest.builder()
                                .sessionId(500L)
                                .questionId(11L)
                                .answerGiven("A")
                                .submissionId(UUID.randomUUID())
                                .build();
                PlacementQuestionResponse submitted = PlacementQuestionResponse.builder()
                                .sessionId(500L)
                                .sessionStatus("COMPLETED")
                                .isTestCompleted(true)
                                .build();
                when(catSessionService.submitAnswer(eq(7L), eq(request), eq(TestPurpose.FINAL), isNull()))
                                .thenReturn(submitted);

                assertThat(service.submitAnswer(7L, request)).isSameAs(submitted);
        }

        @Test
        void complete_scoresSessionCreatesPendingAssessmentEmitsEventAndLeavesOnboardingUntouched() {
                PlacementTestSession session = readyToCompleteSession(500L, 2, 25);
                List<PlacementTestAnswer> answers = Collections.nCopies(25, PlacementTestAnswer.builder().build());
                SessionScore score = sampleScore();
                LocalDateTime completedAt = LocalDateTime.of(2026, 10, 30, 16, 0);
                CourseAssessment pending = CourseAssessment.builder()
                                .id(77L)
                                .studentId(7L)
                                .roadmapVersion(2)
                                .sessionId(500L)
                                .status(CourseAssessmentStatus.PENDING)
                                .cefrAfter(CefrLevel.B1)
                                .completedAt(completedAt)
                                .build();

                when(catSessionService.requireSessionForUpdate(500L, 7L, TestPurpose.FINAL)).thenReturn(session);
                when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(false);
                when(catSessionService.getSessionAnswers(500L)).thenReturn(answers);
                when(catSessionService.maxQuestions(TestPurpose.FINAL)).thenReturn(25);
                when(catSessionService.scoreSession(session, answers)).thenReturn(score);
                when(finalAssessmentService.createPending(7L, 2, 500L, score)).thenReturn(pending);

                FinalTestCompleteResponse response = service.complete(500L, 7L);

                assertThat(session.getIsCompleted()).isTrue();
                assertThat(session.getCurrentQuestionId()).isNull();
                verify(sessionRepository).save(session);
                verifyNoInteractions(onboardingRepository);

                assertThat(response.getAssessmentId()).isEqualTo(77L);
                assertThat(response.getOverallCefr()).isEqualTo("B1");
                assertThat(response.getSkills()).hasSize(5);
                assertThat(response.getSkills().get(0).getSkill()).isEqualTo("VOCABULARY");
                assertThat(response.getSkills().get(0).getCefr()).isEqualTo("B2");
                assertThat(response.getSkills().get(0).getScore()).isEqualTo((short) 76);

                ArgumentCaptor<LearningEventRequest> eventCaptor = ArgumentCaptor.forClass(LearningEventRequest.class);
                verify(learningEventOutboxService).saveOutbox(eventCaptor.capture());
                LearningEventRequest event = eventCaptor.getValue();
                assertThat(event.getStudentId()).isEqualTo(7L);
                assertThat(event.getEventType()).isEqualTo(LearningEventType.FINAL_TEST_COMPLETED);
                assertThat(event.getSource()).isEqualTo(LearningEventSource.PLACEMENT_SESSION);
                assertThat(event.getSourceReference()).isEqualTo("FINAL_TEST:2");
                assertThat(event.getEntityType()).isEqualTo("PLACEMENT_SESSION");
                assertThat(event.getEntityId()).isEqualTo(500L);
                assertThat(event.getOccurredAt()).isEqualTo(completedAt);
                assertThat(event.getPayload().path("overallCefr").asText()).isEqualTo("B1");
                assertThat(event.getPayload().path("skipped").asBoolean()).isFalse();
                assertThat(event.getPayload().path("assessmentId").asLong()).isEqualTo(77L);
                assertThat(event.getPayload().path("roadmapVersion").asInt()).isEqualTo(2);
                assertThat(event.getPayload().path("skills").path("VOCABULARY").path("score").asInt()).isEqualTo(76);
                assertThat(event.getPayload().path("skills").path("VOCABULARY").path("cefr").asText()).isEqualTo("B2");
        }

        @Test
        void complete_throwsPlacementTestIncompleteWhenFewerThanMaxQuestionsAnswered() {
                PlacementTestSession session = readyToCompleteSession(500L, 2, 24);
                when(catSessionService.requireSessionForUpdate(500L, 7L, TestPurpose.FINAL)).thenReturn(session);
                when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(false);
                when(catSessionService.getSessionAnswers(500L))
                                .thenReturn(Collections.nCopies(24, PlacementTestAnswer.builder().build()));
                when(catSessionService.maxQuestions(TestPurpose.FINAL)).thenReturn(25);

                assertThatThrownBy(() -> service.complete(500L, 7L))
                                .isInstanceOf(AppException.class)
                                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                                                .isEqualTo(ErrorCode.PLACEMENT_TEST_INCOMPLETE));

                verifyNoInteractions(finalAssessmentService, learningEventOutboxService);
        }

        @Test
        void complete_throws5102WhenSecondSubmitOrUniqueConstraintViolationOccurs() {
                PlacementTestSession completedSession = readyToCompleteSession(500L, 2, 25);
                completedSession.setIsCompleted(true);
                when(catSessionService.requireSessionForUpdate(500L, 7L, TestPurpose.FINAL))
                                .thenReturn(completedSession);
                when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(true);

                assertThatThrownBy(() -> service.complete(500L, 7L))
                                .isInstanceOf(AppException.class)
                                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                                                .isEqualTo(ErrorCode.FINAL_TEST_ALREADY_TAKEN));

                PlacementTestSession concurrentSession = readyToCompleteSession(501L, 2, 25);
                List<PlacementTestAnswer> answers = Collections.nCopies(25, PlacementTestAnswer.builder().build());
                SessionScore score = sampleScore();
                when(catSessionService.requireSessionForUpdate(501L, 7L, TestPurpose.FINAL))
                                .thenReturn(concurrentSession);
                when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(false);
                when(catSessionService.getSessionAnswers(501L)).thenReturn(answers);
                when(catSessionService.maxQuestions(TestPurpose.FINAL)).thenReturn(25);
                when(catSessionService.scoreSession(concurrentSession, answers)).thenReturn(score);
                when(finalAssessmentService.createPending(7L, 2, 501L, score))
                                .thenThrow(new DataIntegrityViolationException("uk_course_assessment_version"));

                assertThatThrownBy(() -> service.complete(501L, 7L))
                                .isInstanceOf(AppException.class)
                                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                                                .isEqualTo(ErrorCode.FINAL_TEST_ALREADY_TAKEN));

                verifyNoInteractions(learningEventOutboxService);
        }

        @Test
        void skip_closesActiveSessionUsesLearnerModelCefrAndCreatesSkippedReportWithoutEvent() {
                mockEligibleForStart();
                PlacementTestSession active = PlacementTestSession.builder()
                                .id(600L)
                                .student(student)
                                .purpose(TestPurpose.FINAL)
                                .roadmapVersion(2)
                                .currentQuestionId(19L)
                                .isCompleted(false)
                                .build();
                when(sessionRepository.findActiveByStudentIdAndPurposeForUpdate(7L, TestPurpose.FINAL))
                                .thenReturn(Optional.of(active));
                when(learnerProfileRepository.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder()
                                .studentId(7L)
                                .cefrLevel(CefrLevel.B1)
                                .build()));
                when(finalAssessmentService.createSkipped(7L, 2, CefrLevel.B1))
                                .thenReturn(CourseAssessment.builder().id(88L).skipped(true).build());

                FinalTestSkipResponse response = service.skip(7L);

                assertThat(response.getAssessmentId()).isEqualTo(88L);
                assertThat(active.getIsCompleted()).isTrue();
                assertThat(active.getCurrentQuestionId()).isNull();
                verify(sessionRepository).saveAndFlush(active);
                verify(finalAssessmentService).createSkipped(7L, 2, CefrLevel.B1);
                verifyNoInteractions(learningEventOutboxService);
        }

        @Test
        void skip_fallsBackToOnboardingCefrAndTranslatesUniqueViolationTo5102() {
                mockEligibleForStart();
                when(sessionRepository.findActiveByStudentIdAndPurposeForUpdate(7L, TestPurpose.FINAL))
                                .thenReturn(Optional.empty());
                when(learnerProfileRepository.findById(7L)).thenReturn(Optional.empty());
                when(finalAssessmentService.createSkipped(7L, 2, CefrLevel.A2))
                                .thenThrow(new DataIntegrityViolationException("uk_course_assessment_version"));

                assertThatThrownBy(() -> service.skip(7L))
                                .isInstanceOf(AppException.class)
                                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                                                .isEqualTo(ErrorCode.FINAL_TEST_ALREADY_TAKEN));
        }

        private PlacementTestSession readyToCompleteSession(Long sessionId, int roadmapVersion, int currentIndex) {
                return PlacementTestSession.builder()
                                .id(sessionId)
                                .student(student)
                                .purpose(TestPurpose.FINAL)
                                .roadmapVersion(roadmapVersion)
                                .currentQuestionIndex(currentIndex)
                                .startedAt(LocalDateTime.now().minusMinutes(10))
                                .lastActivityAt(LocalDateTime.now().minusMinutes(1))
                                .isCompleted(false)
                                .build();
        }

        private SessionScore sampleScore() {
                Map<Skill, CefrLevel> skillCefrs = new EnumMap<>(Skill.class);
                skillCefrs.put(Skill.VOCABULARY, CefrLevel.B2);
                skillCefrs.put(Skill.GRAMMAR, CefrLevel.B1);
                skillCefrs.put(Skill.READING, CefrLevel.B1);
                skillCefrs.put(Skill.LISTENING, CefrLevel.A2);
                skillCefrs.put(Skill.PRONUNCIATION, CefrLevel.B1);
                SkillScores scores = SkillScores.builder()
                                .vocab((short) 76)
                                .grammar((short) 64)
                                .reading((short) 68)
                                .listening((short) 48)
                                .pronunciation((short) 62)
                                .build();
                return new SessionScore(CefrLevel.B1, skillCefrs, scores);
        }

        private void mockEligibleForStart() {
                when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(student));
                when(onboardingRepository.findByStudentId(7L)).thenReturn(Optional.of(onboarding));
                when(learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                                7L, LearningEventType.ROADMAP_COMPLETED, "7:2:ALL")).thenReturn(true);
                when(courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(7L, 2)).thenReturn(false);
        }
}
