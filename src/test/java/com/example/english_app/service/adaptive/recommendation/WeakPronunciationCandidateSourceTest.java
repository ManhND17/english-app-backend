package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.repository.ipa.PhonemeStatProjection;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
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
    private final WeakPronunciationCandidateSource source = new WeakPronunciationCandidateSource(
            repository, new AdaptiveRecommendationProperties(), new ObjectMapper());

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

    private PhonemeStatProjection stat(int phonemeId, double avgScore) {
        PhonemeStatProjection stat = mock(PhonemeStatProjection.class);
        when(stat.getPhonemeId()).thenReturn((short) phonemeId);
        when(stat.getAvgScore()).thenReturn(avgScore);
        when(stat.getPracticeCount()).thenReturn(4L);
        return stat;
    }
}
