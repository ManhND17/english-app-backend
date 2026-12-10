package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.repository.adaptive.RecommendationEventRepository;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.TodayPlan;
import com.example.english_app.entity.adaptive.TodayPlanItem;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemStatus;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.adaptive.TodayPlanItemRepository;
import com.example.english_app.repository.adaptive.TodayPlanRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TodayPlanServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private OnboardingRepository onboardingRepository;
    @Mock private LearnerProfileService learnerProfileService;
    @Mock private LearnerSkillStateRepository skillRepository;
    @Mock private RoadmapProgressService roadmapProgressService;
    @Mock private TodayPlanCompletionService completionService;
    @Mock private TodayPlanRepository planRepository;
    @Mock private TodayPlanItemRepository itemRepository;
    @Mock private StudentStatRepository statRepository;
    @Mock private StudentDailyActivityRepository dailyActivityRepository;
    @Mock private GoalSurveyParser goalSurveyParser;
    @Mock private TodayPlanFreshness freshness;
    @Mock private jakarta.persistence.EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private TodayPlanService service;
    private TodayPlanCandidate candidate;
    private List<TodayPlanCandidate> candidates;

    @BeforeEach
    void setUp() {
        AdaptiveRecommendationProperties properties = new AdaptiveRecommendationProperties();
        candidate = new TodayPlanCandidate(
                TodayPlanItemType.PRONUNCIATION,
                "Practice /i:/",
                "Nghe mẫu và luyện phát âm qua các từ see, tea.",
                LearnerSkill.PRONUNCIATION,
                objectMapper.createObjectNode().put("phonemeId", 7),
                objectMapper.createObjectNode().put("route", "IPA_PHONEME").put("phonemeId", 7),
                RecommendationReasonCode.WEAK_PHONEME,
                objectMapper.createObjectNode().put("avgScore", 45),
                null,
                3,
                0,
                1,
                objectMapper.createObjectNode().put("phonemeId", 7),
                new RecommendationFeatures(0.55, 1, null, null, true, false, null),
                null);
        TodayPlanCandidateSource source = context -> candidates != null ? candidates : List.of(candidate);
        service = new TodayPlanService(
                userRepository,
                onboardingRepository,
                learnerProfileService,
                skillRepository,
                roadmapProgressService,
                List.of(source),
                new RecommendationScorer(properties),
                new RecommendationLog(mock(RecommendationEventRepository.class),
                        new RecommendationScorer(properties), objectMapper),
                completionService,
                planRepository,
                itemRepository,
                statRepository,
                dailyActivityRepository,
                goalSurveyParser,
                freshness,
                properties,
                objectMapper,
                entityManager);
    }

    @Test
    void createsPersistedPlanWithStableServerOwnedProgressContract() {
        User user = User.builder().id(1L).build();
        StudentOnboarding onboarding = StudentOnboarding.builder()
                .student(user)
                .roadmapJson("{}")
                .build();
        LearnerProfile profile = LearnerProfile.builder()
                .studentId(1L)
                .profileVersion(3L)
                .build();
        RoadmapProgressResponse progress = RoadmapProgressResponse.builder().milestones(List.of()).build();

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(onboardingRepository.findByStudentIdWithUser(1L)).thenReturn(Optional.of(onboarding));
        when(goalSurveyParser.parse(any())).thenReturn(new GoalSurveyParser.ParsedGoalSurvey(
                com.example.english_app.entity.enums.LearningGoal.GENERAL,
                List.of(),
                List.of(LearnerSkill.PRONUNCIATION),
                15));
        when(learnerProfileService.ensureProfile(1L)).thenReturn(profile);
        when(skillRepository.findByStudentIdOrderBySkillAsc(1L)).thenReturn(List.of());
        when(roadmapProgressService.compute(onboarding)).thenReturn(
                new RoadmapProgressService.RoadmapProgressResult(new RoadmapResponse(), progress));
        when(planRepository.findForUpdate(any(), any(), any())).thenReturn(Optional.empty());
        when(planRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            TodayPlan plan = invocation.getArgument(0);
            plan.setId(99L);
            return plan;
        });
        when(statRepository.findByStudentId(1L)).thenReturn(Optional.empty());
        when(dailyActivityRepository.findByStudentIdAndActivityDate(any(), any()))
                .thenReturn(Optional.empty());
        when(completionService.hasLearningActivitySince(any(), any())).thenReturn(false);

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getRevision()).isEqualTo(1);
        assertThat(response.getBudgetMinutes()).isEqualTo(15);
        assertThat(response.getEstimatedMinutes()).isEqualTo(3);
        assertThat(response.getCompletedMinutes()).isZero();
        assertThat(response.isCompleted()).isFalse();
        assertThat(response.getNextRecommendationId()).hasSize(64);
        assertThat(response.getActivities()).singleElement().satisfies(item -> {
            assertThat(item.getRecommendationId()).isEqualTo(response.getNextRecommendationId());
            assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.TODO);
            assertThat(item.getProgressPercent()).isEqualByComparingTo("0.00");
            assertThat(item.getTitle()).isEqualTo("Practice /i:/");
            assertThat(item.getDescription()).isEqualTo("Nghe mẫu và luyện phát âm qua các từ see, tea.");
            assertThat(item.getNavigation().path("route").asText()).isEqualTo("IPA_PHONEME");
        });
    }

    @Test
    void unchangedStoredPlanIsServedWithoutLockingOrRebuilding() {
        StudentOnboarding onboarding = StudentOnboarding.builder().student(User.builder().id(1L).build()).build();
        TodayPlan stored = TodayPlan.builder().id(99L).studentId(1L).revision(4).budgetMinutes(15)
                .estimatedMinutes(3).completedMinutes(0).build();
        TodayPlanItem item = TodayPlanItem.builder().recommendationId("r1").type(TodayPlanItemType.PRONUNCIATION)
                .status(TodayPlanItemStatus.TODO).position(0).estimatedMinutes(3).completedUnits(0).totalUnits(1)
                .build();
        when(onboardingRepository.findByStudentIdWithUser(1L)).thenReturn(Optional.of(onboarding));
        when(goalSurveyParser.parse(any())).thenReturn(new GoalSurveyParser.ParsedGoalSurvey(
                com.example.english_app.entity.enums.LearningGoal.GENERAL, List.of(), List.of(), 15));
        when(planRepository.findByStudentIdAndPlanDateAndTimezone(any(), any(), any()))
                .thenReturn(Optional.of(stored));
        when(freshness.isFresh(any(), org.mockito.ArgumentMatchers.eq(15), any())).thenReturn(true);
        when(itemRepository.findByPlanIdOrderByPositionAsc(99L)).thenReturn(new java.util.ArrayList<>(List.of(item)));
        when(completionService.reconcileWithRoadmapDone(any(), any(), anyMap(), any())).thenReturn(false);

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getRevision()).isEqualTo(4);
        assertThat(response.getActivities()).singleElement()
                .satisfies(activity -> assertThat(activity.getRecommendationId()).isEqualTo("r1"));
        verify(userRepository, never()).findByIdForUpdate(any());
        verify(roadmapProgressService, never()).compute(any(StudentOnboarding.class));
        verify(planRepository, never()).save(any());
    }

    @Test
    void stalePlanTakesTheLockingRebuild() {
        StudentOnboarding onboarding = StudentOnboarding.builder().student(User.builder().id(1L).build()).build();
        when(onboardingRepository.findByStudentIdWithUser(1L)).thenReturn(Optional.of(onboarding));
        when(goalSurveyParser.parse(any())).thenReturn(new GoalSurveyParser.ParsedGoalSurvey(
                com.example.english_app.entity.enums.LearningGoal.GENERAL, List.of(), List.of(), 15));
        when(freshness.isFresh(any(), org.mockito.ArgumentMatchers.anyInt(), any())).thenReturn(false);
        when(userRepository.findByIdForUpdate(1L)).thenThrow(new IllegalStateException("rebuild reached"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.getTodayPlan(1L, null))
                .hasMessage("rebuild reached");
    }

    @Test
    void refreshesExistingPlanAfterLocking() {
        User user = User.builder().id(1L).build();
        StudentOnboarding onboarding = StudentOnboarding.builder().student(user).roadmapJson("{}").build();
        LearnerProfile profile = LearnerProfile.builder().studentId(1L).profileVersion(1L).build();
        RoadmapProgressResponse progress = RoadmapProgressResponse.builder().roadmapVersion(1).milestones(List.of()).build();
        TodayPlan existing = TodayPlan.builder()
                .id(99L).studentId(1L).revision(1).budgetMinutes(15).inputHash("old-hash")
                .generatedAt(LocalDateTime.now()).expiresAt(LocalDateTime.now().plusDays(1))
                .build();

        when(onboardingRepository.findByStudentIdWithUser(1L)).thenReturn(Optional.of(onboarding));
        when(goalSurveyParser.parse(any())).thenReturn(new GoalSurveyParser.ParsedGoalSurvey(
                com.example.english_app.entity.enums.LearningGoal.GENERAL, List.of(), List.of(), 15));
        when(freshness.isFresh(any(), org.mockito.ArgumentMatchers.eq(15), any())).thenReturn(false);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(learnerProfileService.ensureProfile(1L)).thenReturn(profile);
        when(skillRepository.findByStudentIdOrderBySkillAsc(1L)).thenReturn(List.of());
        when(roadmapProgressService.compute(onboarding)).thenReturn(
                new RoadmapProgressService.RoadmapProgressResult(new RoadmapResponse(), progress));
        when(planRepository.findForUpdate(any(), any(), any())).thenReturn(Optional.of(existing));
        when(itemRepository.findByPlanIdOrderByPositionAsc(99L)).thenReturn(new ArrayList<>());
        when(statRepository.findByStudentId(1L)).thenReturn(Optional.empty());
        when(dailyActivityRepository.findByStudentIdAndActivityDate(any(), any())).thenReturn(Optional.empty());
        when(completionService.hasLearningActivitySince(any(), any())).thenReturn(false);

        service.getTodayPlan(1L, null);

        verify(entityManager).refresh(existing);
    }

    @Test
    void finishingTodaysRoadmapDayDoesNotPullTheNextDayIn() {
        candidate = roadmapCandidate("SPEAKING:5", 4);
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.COMPLETED));

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities()).singleElement()
                .satisfies(activity -> assertThat(activity.getRecommendationId()).isEqualTo("roadmap-today"));
        assertThat(response.isCompleted()).isTrue();
    }

    @Test
    void otherLessonsOfTheStartedDayStayInThePlan() {
        candidate = roadmapCandidate("IPA:IPA_VOWELS_BASIC", 3);
        TodayPlanItem phonemes = roadmapItem("IPA:IPA_VOWELS_BASIC", 3, TodayPlanItemStatus.TODO);
        phonemes.setRecommendationId("roadmap-phonemes");
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.COMPLETED), phonemes);

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities()).hasSize(2);
        assertThat(response.isCompleted()).isFalse();
    }

    @Test
    void aLessonOfTheDayLeftOutOfThisMorningsShareWaitsForTomorrow() {
        candidate = roadmapCandidate("IPA:IPA_VOWELS_BASIC", 3);
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.COMPLETED));

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities()).singleElement()
                .satisfies(activity -> assertThat(activity.getRecommendationId()).isEqualTo("roadmap-today"));
    }

    @Test
    void theFirstPlanOfTheDayGivesTheLessonsThatFitTheMinutesChosenAtOnboarding() {
        candidates = List.of(roadmapCandidate("VOCABULARY:5", 3), roadmapCandidate("SPEAKING:5", 3),
                roadmapCandidate("IPA:IPA_VOWELS_BASIC", 3));
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 2, TodayPlanItemStatus.REMOVED));

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities())
                .filteredOn(activity -> activity.getStatus() != TodayPlanItemStatus.REMOVED)
                .extracting(activity -> activity.getTarget().path("moduleKey").asText())
                .containsExactly("VOCABULARY:5");
    }

    @Test
    void removedRoadmapItemDoesNotBlockTodaysRoadmapDay() {
        candidate = roadmapCandidate("SPEAKING:5", 4);
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.REMOVED));

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities()).singleElement()
                .satisfies(activity -> assertThat(activity.getType()).isEqualTo(TodayPlanItemType.ROADMAP_MODULE))
                .satisfies(activity -> assertThat(activity.getRecommendationId()).isNotEqualTo("roadmap-today"));
    }

    @Test
    void aDayOfferedThisMorningKeepsTheNextDayOutBeforeAnyLessonIsDone() {
        candidate = roadmapCandidate("SPEAKING:5", 4);
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.TODO));

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities())
                .noneMatch(activity -> activity.getTarget().path("day").asInt() == 4);
    }

    @Test
    void aDayOfferedForAnOlderRoadmapDoesNotBlockTheNewRoadmap() {
        candidate = roadmapCandidate("SPEAKING:5", 1);
        TodayPlanItem oldRoadmapItem = roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.COMPLETED);
        ((com.fasterxml.jackson.databind.node.ObjectNode) oldRoadmapItem.getTarget()).put("roadmapVersion", 0);
        stubExistingPlanWith(oldRoadmapItem);

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities())
                .anyMatch(activity -> activity.getTarget().path("day").asInt() == 1);
    }

    @Test
    void keepingTheStreakDoesNotOverwriteTheWeekAndDayOfARoadmapItem() {
        candidate = roadmapCandidate("SPEAKING:5", 3);
        stubExistingPlanWith(roadmapItem("VOCABULARY:5", 3, TodayPlanItemStatus.REMOVED));
        when(statRepository.findByStudentId(1L)).thenReturn(Optional.of(StudentStat.builder()
                .currentStreak((short) 5)
                .lastActivityDate(LocalDate.now(com.example.english_app.config.AppTimeZone.ZONE).minusDays(1))
                .build()));

        var response = service.getTodayPlan(1L, null);

        assertThat(response.getActivities())
                .filteredOn(activity -> activity.getStatus() != TodayPlanItemStatus.REMOVED)
                .singleElement()
                .satisfies(activity -> {
                    assertThat(activity.getReasonCode()).isEqualTo(RecommendationReasonCode.ROADMAP_NEXT);
                    assertThat(activity.getReasonParams().path("day").asInt()).isEqualTo(3);
                });
    }

    private void stubExistingPlanWith(TodayPlanItem... items) {
        User user = User.builder().id(1L).build();
        StudentOnboarding onboarding = StudentOnboarding.builder().student(user).roadmapJson("{}").build();
        LearnerProfile profile = LearnerProfile.builder().studentId(1L).profileVersion(1L).build();
        RoadmapProgressResponse progress = RoadmapProgressResponse.builder().roadmapVersion(1).milestones(List.of()).build();
        TodayPlan existing = TodayPlan.builder()
                .id(99L).studentId(1L).revision(1).budgetMinutes(15).inputHash("old-hash")
                .generatedAt(LocalDateTime.now()).expiresAt(LocalDateTime.now().plusDays(1))
                .build();
        when(onboardingRepository.findByStudentIdWithUser(1L)).thenReturn(Optional.of(onboarding));
        when(goalSurveyParser.parse(any())).thenReturn(new GoalSurveyParser.ParsedGoalSurvey(
                com.example.english_app.entity.enums.LearningGoal.GENERAL, List.of(), List.of(), 15));
        when(freshness.isFresh(any(), org.mockito.ArgumentMatchers.eq(15), any())).thenReturn(false);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(learnerProfileService.ensureProfile(1L)).thenReturn(profile);
        when(skillRepository.findByStudentIdOrderBySkillAsc(1L)).thenReturn(List.of());
        when(roadmapProgressService.compute(onboarding)).thenReturn(
                new RoadmapProgressService.RoadmapProgressResult(new RoadmapResponse(), progress));
        when(planRepository.findForUpdate(any(), any(), any())).thenReturn(Optional.of(existing));
        when(itemRepository.findByPlanIdOrderByPositionAsc(99L)).thenReturn(new ArrayList<>(List.of(items)));
        when(statRepository.findByStudentId(1L)).thenReturn(Optional.empty());
        when(dailyActivityRepository.findByStudentIdAndActivityDate(any(), any())).thenReturn(Optional.empty());
        when(completionService.hasLearningActivitySince(any(), any())).thenReturn(false);
    }

    private TodayPlanItem roadmapItem(String moduleKey, int day, TodayPlanItemStatus status) {
        return TodayPlanItem.builder()
                .recommendationId("roadmap-today")
                .type(TodayPlanItemType.ROADMAP_MODULE)
                .status(status)
                .position(0)
                .estimatedMinutes(5)
                .completedUnits(status == TodayPlanItemStatus.COMPLETED ? 10 : 0)
                .totalUnits(10)
                .target(roadmapTarget(moduleKey, day))
                .build();
    }

    private TodayPlanCandidate roadmapCandidate(String moduleKey, int day) {
        return new TodayPlanCandidate(
                TodayPlanItemType.ROADMAP_MODULE,
                "Next module",
                null,
                LearnerSkill.SPEAKING,
                roadmapTarget(moduleKey, day),
                objectMapper.createObjectNode().put("route", "ROADMAP_MODULE").put("moduleKey", moduleKey),
                RecommendationReasonCode.ROADMAP_NEXT,
                objectMapper.createObjectNode().put("week", 1).put("day", day),
                null,
                8,
                0,
                1,
                objectMapper.createObjectNode().put("moduleKey", moduleKey).put("moduleType", "SPEAKING"),
                new RecommendationFeatures(0.5, 1, null, null, false, true, null),
                null);
    }

    private com.fasterxml.jackson.databind.node.ObjectNode roadmapTarget(String moduleKey, int day) {
        return objectMapper.createObjectNode().put("roadmapVersion", 1).put("moduleKey", moduleKey)
                .put("week", 1).put("day", day);
    }
}
