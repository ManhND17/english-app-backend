package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.dto.response.roadmap.RoadmapStageDay;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.enums.RoadmapCheckpointState;
import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.enums.RoadmapUnlockReason;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoadmapProgressServiceTest {

    @Mock private OnboardingRepository onboardingRepository;
    @Mock private RoadmapContentResolver contentResolver;
    @Mock private RoadmapModuleProgressRepository progressRepository;
    @Mock private RoadmapProgressBatchWriter progressBatchWriter;
    @Mock private StudentVocabularyProgressRepository vocabularyProgressRepository;
    @Mock private SpeakingSessionRepository speakingSessionRepository;
    @Mock private PronunciationPracticeLogRepository pronunciationPracticeLogRepository;
    @Mock private com.example.english_app.repository.practice.SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    @Mock private RoadmapStageCheckpointRepository checkpointRepository;
    private final AdaptiveRoadmapProperties properties = new AdaptiveRoadmapProperties();

    private RoadmapProgressService service;

    @BeforeEach
    void setUp() {
        service = new RoadmapProgressService(
                onboardingRepository,
                contentResolver,
                progressRepository,
                progressBatchWriter,
                new RoadmapContentCompletion(vocabularyProgressRepository, speakingSessionRepository,
                        pronunciationPracticeLogRepository, skillExerciseAttemptRepository, properties),
                checkpointRepository,
                properties);
    }

    @Test
    void calculatesWeightedProgressWithBatchedSourceQueries() {
        RoadmapModule vocabulary = module("VOCABULARY", "VOCABULARY:1", List.of(1L, 2L));
        RoadmapModule ipa = module("IPA_PRONUNCIATION", "IPA:BASIC", List.of(3L, 4L));
        RoadmapModule speaking = module("SPEAKING", "SPEAKING:2", List.of(5L));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(vocabulary, ipa)).build(),
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(speaking)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 3);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L), (short) 1))
                .thenReturn(List.of(1L, 2L));
        when(pronunciationPracticeLogRepository.findPassedPhonemeIds(
                10L, List.of((short) 3, (short) 4), (short) 60)).thenReturn(List.of((short) 3));
        when(speakingSessionRepository.findCompletedScenarioIds(10L, List.of(5)))
                .thenReturn(List.of(5));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                10L, 3)).thenReturn(List.of(
                        progress("VOCABULARY:1", 1, 0, 2, 2, RoadmapModuleStatus.COMPLETED),
                        progress("IPA:BASIC", 1, 1, 1, 2, RoadmapModuleStatus.IN_PROGRESS),
                        progress("SPEAKING:2", 2, 0, 1, 1, RoadmapModuleStatus.COMPLETED)));

        RoadmapProgressResponse result = service.recalculateAll(onboarding).progress();

        assertThat(result.getRoadmapVersion()).isEqualTo(3);
        assertThat(result.getCurrentWeek()).isEqualTo(1);
        assertThat(result.getCurrentModuleKey()).isEqualTo("IPA:BASIC");
        assertThat(result.getCompletedWeeks()).isEqualTo(1);
        assertThat(result.getCompletedModules()).isEqualTo(2);
        assertThat(result.getPercentCompleted()).isEqualTo(80.0);
        assertThat(ipa.getStatus()).isEqualTo(RoadmapItemStatus.IN_PROGRESS);
        assertThat(ipa.getProgressPercent()).isEqualTo(50.0);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RoadmapProgressBatchWriter.ProgressUpdate>> updates =
                ArgumentCaptor.forClass(List.class);
        verify(progressBatchWriter).upsertAll(updates.capture());
        assertThat(updates.getValue()).hasSize(3);
    }

    @Test
    void compute_calculatesProgressWithoutCallingUpsertAll() {
        RoadmapModule vocabulary = module("VOCABULARY", "VOCABULARY:1", List.of(1L, 2L));
        RoadmapModule ipa = module("IPA_PRONUNCIATION", "IPA:BASIC", List.of(3L, 4L));
        RoadmapModule speaking = module("SPEAKING", "SPEAKING:2", List.of(5L));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(vocabulary, ipa)).build(),
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(speaking)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 3);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L), (short) 1))
                .thenReturn(List.of(1L, 2L));
        when(pronunciationPracticeLogRepository.findPassedPhonemeIds(
                10L, List.of((short) 3, (short) 4), (short) 60)).thenReturn(List.of((short) 3));
        when(speakingSessionRepository.findCompletedScenarioIds(10L, List.of(5)))
                .thenReturn(List.of(5));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                10L, 3)).thenReturn(List.of(
                        progress("VOCABULARY:1", 1, 0, 2, 2, RoadmapModuleStatus.COMPLETED),
                        progress("IPA:BASIC", 1, 1, 1, 2, RoadmapModuleStatus.IN_PROGRESS),
                        progress("SPEAKING:2", 2, 0, 1, 1, RoadmapModuleStatus.COMPLETED)));

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        assertThat(result.getRoadmapVersion()).isEqualTo(3);
        assertThat(result.getCurrentWeek()).isEqualTo(1);
        assertThat(result.getCompletedWeeks()).isEqualTo(1);
        assertThat(result.getPercentCompleted()).isEqualTo(80.0);
        verify(progressBatchWriter, never()).upsertAll(any());
    }

    @Test
    void exposesAllModulesInCurrentWeekAndLocksFutureWeeks() {
        RoadmapModule vocabulary = module("VOCABULARY", "VOCABULARY:1", List.of(1L));
        RoadmapModule ipa = module("IPA_PRONUNCIATION", "IPA:BASIC", List.of(2L));
        RoadmapModule speaking = module("SPEAKING", "SPEAKING:2", List.of(3L));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(vocabulary, ipa)).build(),
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(speaking)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 4);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L), (short) 1))
                .thenReturn(List.of());
        when(pronunciationPracticeLogRepository.findPassedPhonemeIds(10L, List.of((short) 2), (short) 60))
                .thenReturn(List.of());
        when(speakingSessionRepository.findCompletedScenarioIds(10L, List.of(3)))
                .thenReturn(List.of());
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                10L, 4)).thenReturn(List.of(
                        progress("VOCABULARY:1", 1, 0, 0, 1, RoadmapModuleStatus.NOT_STARTED),
                        progress("IPA:BASIC", 1, 1, 0, 1, RoadmapModuleStatus.NOT_STARTED),
                        progress("SPEAKING:2", 2, 0, 0, 1, RoadmapModuleStatus.NOT_STARTED)));

        RoadmapProgressResponse result = service.recalculateAll(onboarding).progress();

        assertThat(result.getCurrentModuleKey()).isEqualTo("VOCABULARY:1");
        assertThat(vocabulary.getStatus()).isEqualTo(RoadmapItemStatus.AVAILABLE);
        assertThat(ipa.getStatus()).isEqualTo(RoadmapItemStatus.AVAILABLE);
        assertThat(speaking.getStatus()).isEqualTo(RoadmapItemStatus.LOCKED);
        assertThat(speaking.getUnlockCondition().getReasonCode())
                .isEqualTo(RoadmapUnlockReason.PREVIOUS_WEEK_REQUIRED);
        assertThat(speaking.getUnlockCondition().getPrerequisiteWeek()).isEqualTo(1);
        assertThat(result.isCompleted()).isFalse();
        assertThat(result.getPercentCompleted()).isZero();
    }

    @Test
    void rejectsEmptyModuleInsteadOfReportingFalseCompletion() {
        RoadmapModule empty = module("VOCABULARY", "VOCABULARY:9", List.of());
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(empty)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 1);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);

        assertThatThrownBy(() -> service.recalculateAll(onboarding))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has no content");
        verify(progressBatchWriter, never()).upsertAll(any());
    }

    @Test
    void rejectsEmptyRoadmapInsteadOfReportingAvailable() {
        RoadmapResponse roadmap = roadmap(List.of());
        StudentOnboarding onboarding = onboarding(roadmap, 1);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);

        assertThatThrownBy(() -> service.recalculateAll(onboarding))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no milestones");
        verify(progressBatchWriter, never()).upsertAll(any());
    }

    @Test
    void reportsCompletedRoadmapWithoutCurrentPointers() {
        RoadmapModule vocabulary = module("VOCABULARY", "VOCABULARY:1", List.of(1L));
        RoadmapModule speaking = module("SPEAKING", "SPEAKING:2", List.of(2L));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(vocabulary)).build(),
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(speaking)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 5);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L), (short) 1))
                .thenReturn(List.of(1L));
        when(speakingSessionRepository.findCompletedScenarioIds(10L, List.of(2)))
                .thenReturn(List.of(2));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                10L, 5)).thenReturn(List.of(
                        progress("VOCABULARY:1", 1, 0, 1, 1, RoadmapModuleStatus.COMPLETED),
                        progress("SPEAKING:2", 2, 0, 1, 1, RoadmapModuleStatus.COMPLETED)));

        RoadmapProgressResponse result = service.recalculateAll(onboarding).progress();

        assertThat(result.getStatus()).isEqualTo(RoadmapItemStatus.COMPLETED);
        assertThat(result.isCompleted()).isTrue();
        assertThat(result.getCompletedWeeks()).isEqualTo(2);
        assertThat(result.getPercentCompleted()).isEqualTo(100.0);
        assertThat(result.getCurrentWeek()).isNull();
        assertThat(result.getCurrentModuleKey()).isNull();
        assertThat(result.getNextSuggestedModule()).isNull();
    }

    @Test
    void calculatesProgressForReadingListeningAndGrammarModules() {
        RoadmapModule reading = module("READING", "READING:B1:101", List.of(101L, 102L));
        RoadmapModule listening = module("LISTENING", "LISTENING:B1:201", List.of(201L));
        RoadmapModule grammar = module("GRAMMAR", "GRAMMAR:PAST_SIMPLE", List.of(301L));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(reading, listening, grammar)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 6);

        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        // Exercises 101, 201, 301 are submitted (either directly or via upgraded version lineage)
        when(skillExerciseAttemptRepository.findSubmittedLineageRootIds(10L, List.of(101L, 102L, 201L, 301L)))
                .thenReturn(List.of(101L, 201L, 301L));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(10L, 6))
                .thenReturn(List.of(
                        progress("READING:B1:101", 1, 0, 1, 2, RoadmapModuleStatus.IN_PROGRESS),
                        progress("LISTENING:B1:201", 1, 1, 1, 1, RoadmapModuleStatus.COMPLETED),
                        progress("GRAMMAR:PAST_SIMPLE", 1, 2, 1, 1, RoadmapModuleStatus.COMPLETED)));

        RoadmapProgressResponse result = service.recalculateAll(onboarding).progress();

        assertThat(reading.getStatus()).isEqualTo(RoadmapItemStatus.IN_PROGRESS);
        assertThat(reading.getProgressPercent()).isEqualTo(50.0);
        assertThat(listening.getStatus()).isEqualTo(RoadmapItemStatus.COMPLETED);
        assertThat(listening.getProgressPercent()).isEqualTo(100.0);
        assertThat(grammar.getStatus()).isEqualTo(RoadmapItemStatus.COMPLETED);
        assertThat(grammar.getProgressPercent()).isEqualTo(100.0);
    }

    @Test
    void currentDayIsTheFirstDayOfTheStageWithLessonsLeft() {
        RoadmapModule vocabulary = module("VOCABULARY", "VOCABULARY:1", List.of(1L, 2L, 3L, 4L));
        vocabulary.setDays(List.of(day(1, 1L, 2L), day(2, 3L, 4L)));
        RoadmapModule ipa = module("IPA_PRONUNCIATION", "IPA:BASIC", List.of(10L, 11L));
        ipa.setDays(List.of(day(1, 10L), day(2, 11L)));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(vocabulary, ipa)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 3);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L, 2L, 3L));
        when(pronunciationPracticeLogRepository.findPassedPhonemeIds(10L, List.of((short) 10, (short) 11), (short) 60))
                .thenReturn(List.of((short) 10));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(10L, 3))
                .thenReturn(List.of());

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        assertThat(result.getCurrentWeek()).isEqualTo(1);
        assertThat(result.getCurrentDay()).isEqualTo(2);
        assertThat(result.getCurrentModuleKey()).isEqualTo("VOCABULARY:1");
        RoadmapMilestone stage = result.getMilestones().getFirst();
        assertThat(stage.getCurrentDay()).isEqualTo(2);
        assertThat(stage.getDays()).extracting(RoadmapStageDay::getDayNumber, RoadmapStageDay::getDoneCount,
                        RoadmapStageDay::getTotalCount, RoadmapStageDay::isCompleted)
                .containsExactly(tuple(1, 3, 3, true), tuple(2, 1, 3, false));
        assertThat(vocabulary.getDays().get(1).getDoneCount()).isEqualTo(1);
        assertThat(vocabulary.getDays().get(1).getCompleted()).isFalse();
        assertThat(vocabulary.getDays().get(1).getRemainingContentItemIds()).containsExactly(4L);
    }

    @Test
    void aFinishedStageWaitsForItsCheckpointBeforeTheNextStageOpens() {
        StudentOnboarding onboarding = twoStages(List.of());
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L, 2L, 3L, 4L));

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        RoadmapMilestone first = result.getMilestones().get(0);
        RoadmapMilestone second = result.getMilestones().get(1);
        assertThat(first.getCompleted()).isTrue();
        assertThat(first.getCheckpoint().getState()).isEqualTo(RoadmapCheckpointState.AVAILABLE);
        assertThat(first.getCheckpoint().getQuestionCount()).isEqualTo(4);
        assertThat(second.getAccessible()).isFalse();
        assertThat(second.getUnlockCondition().getReasonCode()).isEqualTo(RoadmapUnlockReason.CHECKPOINT_REQUIRED);
        assertThat(second.getUnlockCondition().getPrerequisiteWeek()).isEqualTo(1);
        assertThat(second.getCheckpoint()).isNull();
        assertThat(result.getPendingCheckpointWeek()).isEqualTo(1);
        assertThat(result.getCurrentWeek()).isEqualTo(1);
        assertThat(result.getCurrentDay()).isNull();
    }

    @Test
    void passingTheCheckpointOpensTheNextStage() {
        StudentOnboarding onboarding = twoStages(List.of(summary(1, 2, 80, 1)));
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L, 2L, 3L, 4L));

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        assertThat(result.getMilestones().get(0).getCheckpoint().getState()).isEqualTo(RoadmapCheckpointState.PASSED);
        assertThat(result.getMilestones().get(0).getCheckpoint().getAttempts()).isEqualTo(2);
        assertThat(result.getMilestones().get(0).getCheckpoint().getBestScorePercent()).isEqualTo(80);
        assertThat(result.getMilestones().get(1).getAccessible()).isTrue();
        assertThat(result.getPendingCheckpointWeek()).isNull();
        assertThat(result.getCurrentWeek()).isEqualTo(2);
    }

    @Test
    void aStageStillBeingLearnedShowsALockedCheckpoint() {
        StudentOnboarding onboarding = twoStages(List.of());
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L));

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        assertThat(result.getMilestones().get(0).getCheckpoint().getState()).isEqualTo(RoadmapCheckpointState.LOCKED);
        assertThat(result.getMilestones().get(1).getUnlockCondition().getReasonCode())
                .isEqualTo(RoadmapUnlockReason.PREVIOUS_WEEK_REQUIRED);
        assertThat(result.getPendingCheckpointWeek()).isNull();
    }

    @Test
    void aStageFinishedBeforeCheckpointsWereRequiredDoesNotLockTheNextOne() {
        properties.getCheckpoint().setRequiredFrom(LocalDateTime.of(2026, 12, 7, 0, 0));
        StudentOnboarding onboarding = twoStages(List.of());
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L, 2L, 3L, 4L));
        RoadmapModuleProgress finished = progress("VOCABULARY:1", 1, 0, 4, 4, RoadmapModuleStatus.COMPLETED);
        finished.setCompletedAt(LocalDateTime.of(2026, 12, 6, 20, 0));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(10L, 3))
                .thenReturn(List.of(finished, progress("SPEAKING:2", 2, 0, 1, 2, RoadmapModuleStatus.IN_PROGRESS)));

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        assertThat(result.getMilestones().get(0).getCheckpoint()).isNull();
        assertThat(result.getMilestones().get(1).getAccessible()).isTrue();
        assertThat(result.getPendingCheckpointWeek()).isNull();
        assertThat(result.getCurrentWeek()).isEqualTo(2);
    }

    @Test
    void practisingTheLockedStageElsewhereDoesNotSkipItsCheckpoint() {
        properties.getCheckpoint().setRequiredFrom(LocalDateTime.of(2026, 12, 7, 0, 0));
        StudentOnboarding onboarding = twoStages(List.of());
        when(vocabularyProgressRepository.findLearnedVocabularyIds(10L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L, 2L, 3L, 4L));
        RoadmapModuleProgress finished = progress("VOCABULARY:1", 1, 0, 4, 4, RoadmapModuleStatus.COMPLETED);
        finished.setCompletedAt(LocalDateTime.of(2026, 12, 8, 9, 0));
        when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(10L, 3))
                .thenReturn(List.of(finished, progress("SPEAKING:2", 2, 0, 1, 2, RoadmapModuleStatus.IN_PROGRESS)));

        RoadmapProgressResponse result = service.compute(onboarding).progress();

        assertThat(result.getMilestones().get(0).getCheckpoint().getState()).isEqualTo(RoadmapCheckpointState.AVAILABLE);
        assertThat(result.getMilestones().get(1).getAccessible()).isFalse();
        assertThat(result.getPendingCheckpointWeek()).isEqualTo(1);
    }

    private StudentOnboarding twoStages(List<RoadmapStageCheckpointRepository.StageSummary> summaries) {
        RoadmapModule vocabulary = module("VOCABULARY", "VOCABULARY:1", List.of(1L, 2L, 3L, 4L));
        RoadmapModule speaking = module("SPEAKING", "SPEAKING:2", List.of(5L, 6L));
        RoadmapResponse roadmap = roadmap(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(vocabulary)).build(),
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(speaking)).build()));
        StudentOnboarding onboarding = onboarding(roadmap, 3);
        when(contentResolver.resolve(onboarding)).thenReturn(roadmap);
        lenient().when(progressRepository.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(10L, 3))
                .thenReturn(List.of());
        when(checkpointRepository.summarize(10L, 3)).thenReturn(summaries);
        return onboarding;
    }

    private static RoadmapStageCheckpointRepository.StageSummary summary(
            int week, long attempts, Integer best, long passed) {
        return new RoadmapStageCheckpointRepository.StageSummary() {
            @Override public Integer getWeekNumber() { return week; }
            @Override public Long getAttempts() { return attempts; }
            @Override public Integer getBestScorePercent() { return best; }
            @Override public Long getPassedCount() { return passed; }
        };
    }

    private static RoadmapModuleDay day(int dayNumber, Long... ids) {
        return RoadmapModuleDay.builder().dayNumber(dayNumber).contentItemIds(List.of(ids)).build();
    }

    private RoadmapResponse roadmap(List<RoadmapMilestone> milestones) {
        return RoadmapResponse.builder()
                .schemaVersion(2)
                .currentCefrLevel("A2")
                .targetCefrLevel("B1")
                .cefrLevel("A2")
                .totalWeeks(milestones.size())
                .milestones(milestones)
                .build();
    }

    private StudentOnboarding onboarding(RoadmapResponse roadmap, int version) {
        return StudentOnboarding.builder()
                .student(User.builder().id(10L).build())
                .roadmapJson("present")
                .roadmapGenerationVersion(version)
                .build();
    }

    private RoadmapModule module(String type, String key, List<Long> ids) {
        return RoadmapModule.builder()
                .type(type)
                .title(key)
                .moduleKey(key)
                .contentItemIds(ids)
                .contentVersion("version")
                .itemCount(ids.size())
                .build();
    }

    private RoadmapModuleProgress progress(
            String key,
            int week,
            int index,
            int done,
            int total,
            RoadmapModuleStatus status) {
        return RoadmapModuleProgress.builder()
                .moduleKey(key)
                .weekNumber(week)
                .moduleIndex(index)
                .doneCount(done)
                .totalCount(total)
                .status(status)
                .build();
    }
}
