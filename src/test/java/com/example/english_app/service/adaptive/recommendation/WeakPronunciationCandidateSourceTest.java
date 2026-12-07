package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.repository.ipa.PhonemeStatProjection;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WeakPronunciationCandidateSourceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 9, 9, 0);

    private final PronunciationPracticeLogRepository repository = mock(PronunciationPracticeLogRepository.class);
    private final IpaPhonemeRepository phonemes = mock(IpaPhonemeRepository.class);
    private final WeakPronunciationCandidateSource source = new WeakPronunciationCandidateSource(
            repository, new AdaptiveRecommendationProperties(), new ObjectMapper(),
            new TodayPlanWording(phonemes, mock(VocabularyRepository.class), mock(SpeakingScenarioRepository.class),
                    mock(SkillExerciseRepository.class)));

    @Test
    void suggestsUpToThreeWeakPhonemesAndSkipsOnesJustPracticed() {
        List<PhonemeStatProjection> stats = List.of(stat(1, 30), stat(2, 35), stat(3, 40), stat(4, 45), stat(5, 90));
        when(repository.findPhonemeStatsByStudentId(7L)).thenReturn(stats);
        when(repository.countPhonemePracticesSince(eq(7L), any(), eq(NOW.minusMinutes(120)))).thenReturn(0L);
        when(repository.countPhonemePracticesSince(eq(7L), eq((short) 2), eq(NOW.minusMinutes(120)))).thenReturn(1L);

        List<TodayPlanCandidate> candidates = source.collect(new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), List.of(), 15),
                null, List.of(), null, null));

        assertThat(candidates).extracting(candidate -> candidate.target().path("phonemeId").asInt())
                .containsExactly(1, 3, 4);
    }

    @Test
    void namesThePhonemeAndItsFirstSystemExampleWords() {
        List<PhonemeStatProjection> stats = List.of(stat(1, 30));
        when(repository.findPhonemeStatsByStudentId(7L)).thenReturn(stats);
        IpaPhoneme phoneme = IpaPhoneme.builder().id((short) 1).symbol("æ").build();
        phoneme.getExampleWords().addAll(List.of(word(phoneme, 4, "bag", ContentScope.SYSTEM),
                word(phoneme, 1, "cat", ContentScope.SYSTEM), word(phoneme, 2, "lamp", ContentScope.COURSE),
                word(phoneme, 3, "apple", ContentScope.SYSTEM), word(phoneme, 5, "hat", ContentScope.SYSTEM)));
        when(phonemes.findAllWithWordsByIdIn(List.of((short) 1))).thenReturn(List.of(phoneme));

        TodayPlanCandidate candidate = source.collect(new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), List.of(), 15),
                null, List.of(), null, null)).getFirst();

        assertThat(candidate.title()).isEqualTo("Luyện phát âm /æ/");
        assertThat(candidate.description()).isEqualTo("Nghe mẫu và luyện phát âm qua các từ cat, apple, bag.");
    }

    private IpaExampleWord word(IpaPhoneme phoneme, long id, String word, ContentScope scope) {
        return IpaExampleWord.builder().id(id).phoneme(phoneme).word(word).contentScope(scope).build();
    }

    private PhonemeStatProjection stat(int phonemeId, double avgScore) {
        PhonemeStatProjection stat = mock(PhonemeStatProjection.class);
        when(stat.getPhonemeId()).thenReturn((short) phonemeId);
        when(stat.getAvgScore()).thenReturn(avgScore);
        when(stat.getPracticeCount()).thenReturn(4L);
        return stat;
    }
}
