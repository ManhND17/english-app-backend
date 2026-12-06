package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.entity.adaptive.TodayPlanItem;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import com.example.english_app.entity.enums.TodayPlanItemStatus;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentCompletion;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TodayPlanCompletionServiceTest {

    @Mock private StudentVocabularyProgressRepository vocabularyRepository;
    @Mock private PronunciationPracticeLogRepository pronunciationRepository;
    @Mock private SpeakingSessionRepository speakingRepository;
    @Mock private AssignmentSubmissionRepository assignmentRepository;
    @Mock private SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    @Mock private RoadmapStageCheckpointRepository checkpointRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private TodayPlanCompletionService service;

    @BeforeEach
    void setUp() {
        service = new TodayPlanCompletionService(
                vocabularyRepository,
                pronunciationRepository,
                speakingRepository,
                assignmentRepository,
                skillExerciseAttemptRepository,
                new RoadmapContentCompletion(vocabularyRepository, speakingRepository, pronunciationRepository,
                        skillExerciseAttemptRepository, new AdaptiveRoadmapProperties()),
                checkpointRepository);
    }

    @Test
    void vocabularySnapshotBecomesPartiallyCompletedFromSourceData() {
        LocalDateTime createdAt = LocalDateTime.now().minusMinutes(10);
        TodayPlanItem item = baseItem(TodayPlanItemType.VOCABULARY_REVIEW, createdAt);
        var snapshot = objectMapper.createObjectNode();
        var ids = snapshot.putArray("vocabularyIds");
        ids.add(10L).add(11L).add(12L);
        item.setSourceSnapshot(snapshot);
        item.setTotalUnits(3);
        when(vocabularyRepository.countPracticedVocabularyIdsSince(
                eq(1L), eq(List.of(10L, 11L, 12L)), eq(createdAt))).thenReturn(2L);

        assertThat(service.reconcile(1L, List.of(item), null, LocalDateTime.now())).isTrue();
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.IN_PROGRESS);
        assertThat(item.getCompletedUnits()).isEqualTo(2);
        assertThat(item.getCompletedAt()).isNull();
    }

    @Test
    void pronunciationCompletionIsIdempotentAndSetsTimestampOnce() {
        LocalDateTime createdAt = LocalDateTime.now().minusMinutes(5);
        LocalDateTime completedAt = LocalDateTime.now();
        TodayPlanItem item = baseItem(TodayPlanItemType.PRONUNCIATION, createdAt);
        item.setTarget(objectMapper.createObjectNode().put("phonemeId", 7));
        when(pronunciationRepository.countPhonemePracticesSince(
                eq(1L), eq((short) 7), eq(createdAt))).thenReturn(1L);

        assertThat(service.reconcile(1L, List.of(item), null, completedAt)).isTrue();
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.COMPLETED);
        assertThat(item.getCompletedAt()).isEqualTo(completedAt);
        assertThat(service.reconcile(1L, List.of(item), null, completedAt.plusMinutes(1))).isFalse();
        assertThat(item.getCompletedAt()).isEqualTo(completedAt);
    }

    @Test
    void directSourceFallbackDetectsActivityWhenEventWorkerHasNotRun() {
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        when(vocabularyRepository.countByStudentIdAndLastPracticedAtGreaterThanEqual(
                1L, startOfDay)).thenReturn(0L);
        when(pronunciationRepository.countByStudentIdAndPracticedAtGreaterThanEqual(
                1L, startOfDay)).thenReturn(1L);

        assertThat(service.hasLearningActivitySince(1L, startOfDay)).isTrue();
    }

    @Test
    void skillExerciseIsDoneOnceSubmittedAfterThePlanItemWasCreated() {
        LocalDateTime createdAt = LocalDateTime.now().minusMinutes(20);
        TodayPlanItem item = baseItem(TodayPlanItemType.SKILL_EXERCISE, createdAt);
        item.setTarget(objectMapper.createObjectNode().put("exerciseId", 12L));
        when(skillExerciseAttemptRepository.existsByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfter(
                12L, 1L, ExerciseAttemptStatus.SUBMITTED, createdAt)).thenReturn(true);

        assertThat(service.reconcile(1L, List.of(item), null, LocalDateTime.now())).isTrue();
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.COMPLETED);
    }

    @Test
    void submittedSkillExerciseCountsAsStudyingToday() {
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        when(skillExerciseAttemptRepository.existsByStudentIdAndStatusAndSubmittedAtGreaterThanEqual(
                1L, ExerciseAttemptStatus.SUBMITTED, startOfDay)).thenReturn(true);

        assertThat(service.hasLearningActivitySince(1L, startOfDay)).isTrue();
    }

    @Test
    void roadmapDayItemCountsOnlyTheWordsOfThatDay() {
        TodayPlanItem item = roadmapDayItem("VOCABULARY", List.of(1L, 2L, 3L, 4L));
        when(vocabularyRepository.findLearnedVocabularyIds(1L, List.of(1L, 2L, 3L, 4L), (short) 1))
                .thenReturn(List.of(1L, 3L));

        assertThat(service.reconcileWithRoadmapDone(
                1L, List.of(item), Map.of("VOCABULARY:5", 25), LocalDateTime.now())).isTrue();
        assertThat(item.getCompletedUnits()).isEqualTo(2);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.IN_PROGRESS);
    }

    @Test
    void roadmapDayItemIsCompletedOnceEveryPhonemeOfTheDayWasPractised() {
        TodayPlanItem item = roadmapDayItem("IPA_PRONUNCIATION", List.of(20L, 21L));
        when(pronunciationRepository.findPassedPhonemeIds(1L, List.of((short) 20, (short) 21), (short) 60))
                .thenReturn(List.of((short) 20, (short) 21));

        service.reconcile(1L, List.of(item), null, LocalDateTime.now());

        assertThat(item.getCompletedUnits()).isEqualTo(2);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.COMPLETED);
    }

    @Test
    void roadmapItemMadeBeforeDaysExistedKeepsCountingTheWholeModule() {
        TodayPlanItem item = baseItem(TodayPlanItemType.ROADMAP_MODULE, LocalDateTime.now().minusMinutes(5));
        item.setTarget(objectMapper.createObjectNode().put("roadmapVersion", 1).put("moduleKey", "VOCABULARY:5"));
        item.setSourceSnapshot(objectMapper.createObjectNode().put("moduleKey", "VOCABULARY:5"));
        item.setTotalUnits(30);

        service.reconcileWithRoadmapDone(1L, List.of(item), Map.of("VOCABULARY:5", 14), LocalDateTime.now());

        assertThat(item.getCompletedUnits()).isEqualTo(14);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.IN_PROGRESS);
    }

    @Test
    void checkpointItemIsCompletedOnceTheStageCheckpointIsPassed() {
        TodayPlanItem item = baseItem(TodayPlanItemType.ROADMAP_CHECKPOINT, LocalDateTime.now().minusMinutes(5));
        item.setTarget(objectMapper.createObjectNode().put("roadmapVersion", 2).put("week", 1));
        when(checkpointRepository.existsByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
                1L, 2, 1, RoadmapCheckpointStatus.PASSED)).thenReturn(true);

        service.reconcile(1L, List.of(item), null, LocalDateTime.now());

        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.COMPLETED);
    }

    @Test
    void aPhonemePractisedBelowTheScoreThresholdDoesNotCount() {
        TodayPlanItem item = roadmapDayItem("IPA_PRONUNCIATION", List.of(20L, 21L));
        when(pronunciationRepository.findPassedPhonemeIds(1L, List.of((short) 20, (short) 21), (short) 60))
                .thenReturn(List.of((short) 21));

        service.reconcile(1L, List.of(item), null, LocalDateTime.now());

        assertThat(item.getCompletedUnits()).isEqualTo(1);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.IN_PROGRESS);
    }

    private TodayPlanItem roadmapDayItem(String moduleType, List<Long> ids) {
        TodayPlanItem item = baseItem(TodayPlanItemType.ROADMAP_MODULE, LocalDateTime.now().minusMinutes(5));
        item.setTarget(objectMapper.createObjectNode().put("roadmapVersion", 1)
                .put("moduleKey", moduleType + ":5").put("week", 1).put("day", 3));
        var snapshot = objectMapper.createObjectNode().put("moduleKey", moduleType + ":5").put("moduleType", moduleType);
        ids.forEach(snapshot.putArray("contentItemIds")::add);
        item.setSourceSnapshot(snapshot);
        item.setTotalUnits(ids.size());
        return item;
    }

    private TodayPlanItem baseItem(TodayPlanItemType type, LocalDateTime createdAt) {
        return TodayPlanItem.builder()
                .type(type)
                .status(TodayPlanItemStatus.TODO)
                .completedUnits(0)
                .totalUnits(1)
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .target(objectMapper.createObjectNode())
                .sourceSnapshot(objectMapper.createObjectNode())
                .build();
    }
}
