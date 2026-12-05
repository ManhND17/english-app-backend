package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.entity.adaptive.TodayPlanItem;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.TodayPlanItemStatus;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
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

    private final ObjectMapper objectMapper = new ObjectMapper();
    private TodayPlanCompletionService service;

    @BeforeEach
    void setUp() {
        service = new TodayPlanCompletionService(
                vocabularyRepository,
                pronunciationRepository,
                speakingRepository,
                assignmentRepository,
                skillExerciseAttemptRepository);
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
    void roadmapItemCountsOnlyWhatWasDoneSinceTodaysBaseline() {
        TodayPlanItem item = roadmapItem(10, 10);

        assertThat(service.reconcileWithRoadmapDone(
                1L, List.of(item), Map.of("VOCABULARY:5", 14), LocalDateTime.now())).isTrue();
        assertThat(item.getCompletedUnits()).isEqualTo(4);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.IN_PROGRESS);
    }

    @Test
    void roadmapItemIsCompletedOnceTodaysShareIsDoneEvenIfTheStudentLearnedMore() {
        TodayPlanItem item = roadmapItem(10, 10);

        service.reconcileWithRoadmapDone(1L, List.of(item), Map.of("VOCABULARY:5", 25), LocalDateTime.now());

        assertThat(item.getCompletedUnits()).isEqualTo(10);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.COMPLETED);
    }

    @Test
    void roadmapItemWithoutBaselineKeepsCountingTheWholeModule() {
        TodayPlanItem item = roadmapItem(null, 30);

        service.reconcileWithRoadmapDone(1L, List.of(item), Map.of("VOCABULARY:5", 14), LocalDateTime.now());

        assertThat(item.getCompletedUnits()).isEqualTo(14);
        assertThat(item.getStatus()).isEqualTo(TodayPlanItemStatus.IN_PROGRESS);
    }

    private TodayPlanItem roadmapItem(Integer baselineDone, int totalUnits) {
        TodayPlanItem item = baseItem(TodayPlanItemType.ROADMAP_MODULE, LocalDateTime.now().minusMinutes(5));
        item.setTarget(objectMapper.createObjectNode().put("roadmapVersion", 1).put("moduleKey", "VOCABULARY:5"));
        var snapshot = objectMapper.createObjectNode().put("moduleKey", "VOCABULARY:5");
        if (baselineDone != null) snapshot.put("baselineDone", baselineDone);
        item.setSourceSnapshot(snapshot);
        item.setTotalUnits(totalUnits);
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
