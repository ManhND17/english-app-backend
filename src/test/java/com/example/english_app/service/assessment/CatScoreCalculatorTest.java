package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.question.Question;
import com.example.english_app.service.onboarding.PlacementResultFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CatScoreCalculatorTest {

    private CatScoreCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new CatScoreCalculator(new PlacementResultFactory(new ObjectMapper()));
    }

    @Test
    void getTargetSkill_cyclesFiveSkillsEvenlyAcross25Questions() {
        Map<Skill, Integer> counts = new EnumMap<>(Skill.class);
        for (int i = 0; i < 25; i++) {
            counts.merge(calculator.getTargetSkill(i), 1, Integer::sum);
        }
        assertThat(counts).containsOnlyKeys(Skill.values());
        assertThat(counts.values()).containsOnly(5);
    }

    @Test
    void updateSkillCatState_clampsAtA1AndC2AndUpdatesProgressPercent() {
        PlacementTestSession session = PlacementTestSession.builder()
                .currentQuestionIndex(5)
                .currentWrongStreak(1)
                .vocabCefrEstimate(CefrLevel.C2)
                .grammarCefrEstimate(CefrLevel.A1)
                .build();

        calculator.updateSkillCatState(session, Skill.VOCABULARY, true, 25);
        assertThat(session.getVocabCefrEstimate()).isEqualTo(CefrLevel.C2);
        assertThat(session.getCurrentWrongStreak()).isZero();
        assertThat(session.getProgressPercent()).isEqualByComparingTo(BigDecimal.valueOf(20.0));

        calculator.updateSkillCatState(session, Skill.GRAMMAR, false, 25);
        assertThat(session.getGrammarCefrEstimate()).isEqualTo(CefrLevel.A1);
        assertThat(session.getCurrentWrongStreak()).isEqualTo(1);
    }

    @Test
    void scoreSession_boundsEstimateByHardestQuestionSeen() {
        PlacementTestSession session = PlacementTestSession.builder()
                .vocabCefrEstimate(CefrLevel.C2)
                .grammarCefrEstimate(CefrLevel.B1)
                .readingCefrEstimate(CefrLevel.B1)
                .listeningCefrEstimate(CefrLevel.B1)
                .pronunciationCefrEstimate(CefrLevel.B1)
                .build();
        List<PlacementTestAnswer> answers = List.of(PlacementTestAnswer.builder()
                .question(Question.builder().skill(Skill.VOCABULARY).cefrLevel(CefrLevel.B2).build())
                .isCorrect(true)
                .build());

        SessionScore score = calculator.scoreSession(session, answers);

        assertThat(score.skillCefrs().get(Skill.VOCABULARY)).isEqualTo(CefrLevel.B2);
        assertThat(score.overall()).isEqualTo(CefrLevel.B1);
    }

    @Test
    void isLegacySession_detectsWhenAllSkillEstimatesAreNull() {
        PlacementTestSession legacy = PlacementTestSession.builder()
                .vocabCefrEstimate(null)
                .grammarCefrEstimate(null)
                .readingCefrEstimate(null)
                .listeningCefrEstimate(null)
                .pronunciationCefrEstimate(null)
                .build();
        assertThat(calculator.isLegacySession(legacy)).isTrue();

        legacy.setVocabCefrEstimate(CefrLevel.A2);
        assertThat(calculator.isLegacySession(legacy)).isFalse();
    }
}
