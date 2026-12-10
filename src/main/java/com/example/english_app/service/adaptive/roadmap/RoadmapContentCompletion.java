package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which roadmap lessons a student has done: a word answered right, a phoneme practised to the score threshold, a
 * scenario completed, an exercise submitted. The roadmap screen and Today Plan both count with this.
 */
@Component
@RequiredArgsConstructor
public class RoadmapContentCompletion {

    private final StudentVocabularyProgressRepository vocabularyProgressRepository;
    private final SpeakingSessionRepository speakingSessionRepository;
    private final PronunciationPracticeLogRepository pronunciationPracticeLogRepository;
    private final SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    private final AdaptiveRoadmapProperties properties;

    public Set<Long> doneIds(Long studentId, String moduleType, Collection<Long> contentIds) {
        if (contentIds.isEmpty()) return Set.of();
        List<Long> ids = List.copyOf(contentIds);
        return switch (moduleType) {
            case RoadmapContentSnapshotService.VOCABULARY -> Set.copyOf(vocabularyProgressRepository
                    .findLearnedVocabularyIds(studentId, ids, (short) properties.getMinCorrectAnswers()));
            case RoadmapContentSnapshotService.SPEAKING -> speakingSessionRepository
                    .findCompletedScenarioIds(studentId, ids.stream().map(Long::intValue).toList()).stream()
                    .map(Integer::longValue).collect(Collectors.toUnmodifiableSet());
            case RoadmapContentSnapshotService.IPA_PRONUNCIATION -> pronunciationPracticeLogRepository
                    .findPassedPhonemeIds(studentId, toShortIds(ids), (short) properties.getMinPronunciationScore())
                    .stream().map(Short::longValue).collect(Collectors.toUnmodifiableSet());
            case RoadmapContentSnapshotService.READING,
                 RoadmapContentSnapshotService.LISTENING,
                 RoadmapContentSnapshotService.GRAMMAR ->
                    Set.copyOf(skillExerciseAttemptRepository.findSubmittedLineageRootIds(studentId, ids));
            default -> throw new IllegalStateException("Unsupported roadmap module type: " + moduleType);
        };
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
