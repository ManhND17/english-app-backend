package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoadmapContentCompletionTest {

    private static final long STUDENT = 7L;
    private static final LocalDateTime STARTED = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Mock private StudentVocabularyProgressRepository vocabularyProgress;
    @Mock private LearningEventRepository learningEvents;
    @Mock private SpeakingSessionRepository speakingSessions;
    @Mock private PronunciationPracticeLogRepository pronunciationLogs;
    @Mock private SkillExerciseAttemptRepository exerciseAttempts;
    @Mock private OnboardingRepository onboardings;
    @Mock private RoadmapVersionRepository roadmapVersions;

    private RoadmapContentCompletion completion;

    @BeforeEach
    void setUp() {
        completion = new RoadmapContentCompletion(vocabularyProgress, learningEvents, speakingSessions,
                pronunciationLogs, exerciseAttempts, onboardings, roadmapVersions, new AdaptiveRoadmapProperties());
    }

    @Test
    void newRoadmapCountsOnlyPracticeSinceItWasMade() {
        when(onboardings.findByStudentId(STUDENT))
                .thenReturn(Optional.of(StudentOnboarding.builder().roadmapGenerationVersion(2).build()));
        when(roadmapVersions.findByStudentIdAndRoadmapVersion(STUDENT, 2))
                .thenReturn(Optional.of(RoadmapVersion.builder().generatedAt(STARTED).build()));
        when(pronunciationLogs.findPassedPhonemeIdsSince(STUDENT, List.of((short) 3, (short) 4), (short) 60, STARTED))
                .thenReturn(List.of());
        when(learningEvents.findVocabularyRememberedSince(STUDENT, List.of(1L, 2L), 1, STARTED))
                .thenReturn(List.of(2L));
        when(speakingSessions.findCompletedScenarioIdsSince(STUDENT, List.of(5), STARTED)).thenReturn(List.of());

        assertThat(completion.doneIds(STUDENT, RoadmapContentSnapshotService.IPA_PRONUNCIATION, List.of(3L, 4L)))
                .isEmpty();
        assertThat(completion.doneIds(STUDENT, RoadmapContentSnapshotService.VOCABULARY, List.of(1L, 2L)))
                .containsExactly(2L);
        assertThat(completion.doneIds(STUDENT, RoadmapContentSnapshotService.SPEAKING, List.of(5L))).isEmpty();
        verify(pronunciationLogs, never()).findPassedPhonemeIds(any(), anyList(), anyShort());
        verify(vocabularyProgress, never()).findLearnedVocabularyIds(any(), anyList(), anyShort());
    }

    @Test
    void roadmapWithoutARecordedVersionKeepsTheWholeHistory() {
        when(onboardings.findByStudentId(STUDENT))
                .thenReturn(Optional.of(StudentOnboarding.builder().roadmapGenerationVersion(1).build()));
        when(roadmapVersions.findByStudentIdAndRoadmapVersion(STUDENT, 1)).thenReturn(Optional.empty());
        when(pronunciationLogs.findPassedPhonemeIds(STUDENT, List.of((short) 3), (short) 60))
                .thenReturn(List.of((short) 3));

        assertThat(completion.doneIds(STUDENT, RoadmapContentSnapshotService.IPA_PRONUNCIATION, List.of(3L)))
                .containsExactly(3L);
    }

    @Test
    void exercisesDoneInAnEarlierRoadmapStillCount() {
        when(exerciseAttempts.findSubmittedLineageRootIds(STUDENT, List.of(9L))).thenReturn(List.of(9L));

        assertThat(completion.doneIds(STUDENT, RoadmapContentSnapshotService.READING, List.of(9L), STARTED))
                .containsExactly(9L);
        verify(learningEvents, never()).findVocabularyRememberedSince(any(), anyList(), eq(1), any());
    }
}
