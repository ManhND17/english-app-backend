package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.service.assessment.StrengthWeaknessRanker.Ranking;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.example.english_app.entity.enums.CefrLevel.A2;
import static com.example.english_app.entity.enums.CefrLevel.B1;
import static com.example.english_app.entity.enums.CefrLevel.B2;
import static com.example.english_app.entity.enums.LearnerSkill.GRAMMAR;
import static com.example.english_app.entity.enums.LearnerSkill.LISTENING;
import static com.example.english_app.entity.enums.LearnerSkill.PRONUNCIATION;
import static com.example.english_app.entity.enums.LearnerSkill.READING;
import static com.example.english_app.entity.enums.LearnerSkill.SPEAKING;
import static com.example.english_app.entity.enums.LearnerSkill.VOCABULARY;
import static org.assertj.core.api.Assertions.assertThat;

class StrengthWeaknessRankerTest {

    @Test
    void ranksByLevelThenGainAndNeverPutsASkillOnBothSides() {
        List<SkillMetric> metrics = List.of(
                tested(READING, A2, B2, 70),
                tested(VOCABULARY, A2, B1, 60),
                tested(GRAMMAR, B1, B1, 58),
                tested(LISTENING, A2, A2, 40),
                tested(PRONUNCIATION, A2, B1, 55));

        Ranking ranking = StrengthWeaknessRanker.rank(metrics, B1, false);

        // READING is the highest; VOCABULARY and PRONUNCIATION gained one level, GRAMMAR none.
        assertThat(ranking.strengths()).containsExactly(READING, VOCABULARY, PRONUNCIATION);
        // LISTENING is a full level below B1 so it is always weak; GRAMMAR is the only other skill left at B1.
        assertThat(ranking.weaknesses()).containsExactly(LISTENING, GRAMMAR);
    }

    @Test
    void everySkillAFullLevelBelowTheOverallIsWeakFirst() {
        List<SkillMetric> metrics = List.of(
                tested(READING, A2, B2, 70),
                tested(VOCABULARY, A2, B2, 72),
                tested(GRAMMAR, A2, B1, 50),
                tested(LISTENING, A2, A2, 40),
                tested(PRONUNCIATION, B1, A2, 45));

        Ranking ranking = StrengthWeaknessRanker.rank(metrics, B2, false);

        // Pronunciation dropped a level, so with the same CEFR as listening it is weaker.
        assertThat(ranking.weaknesses()).containsExactly(PRONUNCIATION, LISTENING, GRAMMAR);
        assertThat(ranking.strengths()).containsExactly(VOCABULARY, READING);
    }

    @Test
    void withoutAPlacementTheGainIsIgnored() {
        List<SkillMetric> metrics = List.of(
                tested(READING, null, B1, 60),
                tested(VOCABULARY, null, B1, 75),
                tested(GRAMMAR, null, B1, 50),
                tested(LISTENING, null, A2, 40),
                tested(PRONUNCIATION, null, B1, 55));

        Ranking ranking = StrengthWeaknessRanker.rank(metrics, B1, true);

        assertThat(ranking.strengths()).containsExactly(VOCABULARY, READING, PRONUNCIATION);
        assertThat(ranking.weaknesses()).containsExactly(LISTENING, GRAMMAR);
    }

    @Test
    void speakingIsNeverRanked() {
        List<SkillMetric> metrics = List.of(
                tested(READING, A2, B1, 60),
                new SkillMetric(SPEAKING, false, null, A2, null, 30, 30, 12));

        Ranking ranking = StrengthWeaknessRanker.rank(metrics, B1, false);

        assertThat(ranking.strengths()).containsExactly(READING);
        assertThat(ranking.weaknesses()).doesNotContain(SPEAKING);
    }

    @Test
    void allAtTheOverallLevelSplitsWithoutOverlap() {
        List<SkillMetric> metrics = List.of(
                tested(READING, B1, B1, 60),
                tested(VOCABULARY, B1, B1, 70),
                tested(GRAMMAR, B1, B1, 50),
                tested(LISTENING, B1, B1, 55),
                tested(PRONUNCIATION, B1, B1, 65));

        Ranking ranking = StrengthWeaknessRanker.rank(metrics, B1, false);

        assertThat(ranking.strengths()).containsExactly(VOCABULARY, PRONUNCIATION, READING);
        assertThat(ranking.weaknesses()).containsExactly(GRAMMAR, LISTENING);
    }

    private static SkillMetric tested(LearnerSkill skill, CefrLevel before, CefrLevel after, int scoreAfter) {
        return new SkillMetric(skill, true, before, after, null, scoreAfter, null, 5);
    }
}
