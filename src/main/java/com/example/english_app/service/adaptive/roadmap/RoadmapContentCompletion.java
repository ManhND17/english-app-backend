package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which roadmap lessons a student has done: a word answered right, a phoneme practised to the score threshold, a
 * scenario completed, an exercise submitted. The roadmap screen and Today Plan both count with this.
 *
 * <p>Words, phonemes and scenarios count only from the moment the current roadmap was made, so a new roadmap starts
 * at 0% even when it repeats them. Exercises count from any time: the next roadmap already avoids those done.
 */
@Component
@RequiredArgsConstructor
public class RoadmapContentCompletion {

    private final StudentVocabularyProgressRepository vocabularyProgressRepository;
    private final LearningEventRepository learningEventRepository;
    private final SpeakingSessionRepository speakingSessionRepository;
    private final PronunciationPracticeLogRepository pronunciationPracticeLogRepository;
    private final SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    private final OnboardingRepository onboardingRepository;
    private final RoadmapVersionRepository roadmapVersionRepository;
    private final AdaptiveRoadmapProperties properties;

    /** Done lessons of the student's current roadmap. */
    public Set<Long> doneIds(Long studentId, String moduleType, Collection<Long> contentIds) {
        if (contentIds.isEmpty()) return Set.of();
        return doneIds(studentId, moduleType, contentIds, currentRoadmapStartedAt(studentId));
    }

    /** {@code roadmapStartedAt} null counts the whole history, for roadmaps made before versions were recorded. */
    public Set<Long> doneIds(Long studentId, String moduleType, Collection<Long> contentIds,
                             LocalDateTime roadmapStartedAt) {
        if (contentIds.isEmpty()) return Set.of();
        List<Long> ids = List.copyOf(contentIds);
        return switch (moduleType) {
            case RoadmapContentSnapshotService.VOCABULARY -> Set.copyOf(roadmapStartedAt == null
                    ? vocabularyProgressRepository.findLearnedVocabularyIds(studentId, ids,
                            (short) properties.getMinCorrectAnswers())
                    : learningEventRepository.findVocabularyRememberedSince(studentId, ids,
                            properties.getMinCorrectAnswers(), roadmapStartedAt));
            case RoadmapContentSnapshotService.SPEAKING -> {
                List<Integer> scenarioIds = ids.stream().map(Long::intValue).toList();
                yield (roadmapStartedAt == null
                        ? speakingSessionRepository.findCompletedScenarioIds(studentId, scenarioIds)
                        : speakingSessionRepository.findCompletedScenarioIdsSince(studentId, scenarioIds,
                                roadmapStartedAt))
                        .stream().map(Integer::longValue).collect(Collectors.toUnmodifiableSet());
            }
            case RoadmapContentSnapshotService.IPA_PRONUNCIATION -> {
                short minScore = (short) properties.getMinPronunciationScore();
                yield (roadmapStartedAt == null
                        ? pronunciationPracticeLogRepository.findPassedPhonemeIds(studentId, toShortIds(ids), minScore)
                        : pronunciationPracticeLogRepository.findPassedPhonemeIdsSince(studentId, toShortIds(ids),
                                minScore, roadmapStartedAt))
                        .stream().map(Short::longValue).collect(Collectors.toUnmodifiableSet());
            }
            case RoadmapContentSnapshotService.READING,
                 RoadmapContentSnapshotService.LISTENING,
                 RoadmapContentSnapshotService.GRAMMAR ->
                    Set.copyOf(skillExerciseAttemptRepository.findSubmittedLineageRootIds(studentId, ids));
            default -> throw new IllegalStateException("Unsupported roadmap module type: " + moduleType);
        };
    }

    /** When the given roadmap version was made; null for one made before versions were recorded. */
    public LocalDateTime roadmapStartedAt(Long studentId, int roadmapVersion) {
        return roadmapVersionRepository.findByStudentIdAndRoadmapVersion(studentId, roadmapVersion)
                .map(RoadmapVersion::getGeneratedAt)
                .orElse(null);
    }

    private LocalDateTime currentRoadmapStartedAt(Long studentId) {
        return onboardingRepository.findByStudentId(studentId)
                .map(onboarding -> onboarding.getRoadmapGenerationVersion() == null ? null
                        : roadmapStartedAt(studentId, onboarding.getRoadmapGenerationVersion()))
                .orElse(null);
    }

    private static List<Short> toShortIds(List<Long> ids) {
        return ids.stream().map(id -> {
            if (id < 0 || id > Short.MAX_VALUE) {
                throw new IllegalStateException("Roadmap content ID is outside SMALLINT range: " + id);
            }
            return id.shortValue();
        }).toList();
    }
}
