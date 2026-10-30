package com.example.english_app.service.assessment;

import com.example.english_app.service.assessment.RoadmapRecommender.Recommendation;
import com.example.english_app.service.assessment.RoadmapRecommender.Rule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.example.english_app.entity.enums.CefrLevel.A2;
import static com.example.english_app.entity.enums.CefrLevel.B1;
import static com.example.english_app.entity.enums.CefrLevel.B2;
import static com.example.english_app.entity.enums.CefrLevel.C2;
import static com.example.english_app.entity.enums.LearnerSkill.GRAMMAR;
import static com.example.english_app.entity.enums.LearnerSkill.LISTENING;
import static com.example.english_app.entity.enums.LearnerSkill.SPEAKING;
import static org.assertj.core.api.Assertions.assertThat;

class RoadmapRecommenderTest {

    @Test
    void aHigherLevelAimsOneLevelUp() {
        Recommendation recommendation = RoadmapRecommender.recommend(A2, B1, List.of(LISTENING), List.of(), 20);

        assertThat(recommendation.rule()).isEqualTo(Rule.LEVEL_UP);
        assertThat(recommendation.targetCefr()).isEqualTo(B2);
        assertThat(recommendation.dailyStudyMinutes()).isEqualTo(20);
    }

    @Test
    void theSameLevelHoldsIt() {
        Recommendation recommendation = RoadmapRecommender.recommend(B1, B1, List.of(), List.of(), null);

        assertThat(recommendation.rule()).isEqualTo(Rule.HOLD);
        assertThat(recommendation.targetCefr()).isEqualTo(B1);
    }

    @Test
    void aLowerLevelReviewsAtTheNewLevel() {
        Recommendation recommendation = RoadmapRecommender.recommend(B2, B1, List.of(), List.of(), null);

        assertThat(recommendation.rule()).isEqualTo(Rule.REVIEW);
        assertThat(recommendation.targetCefr()).isEqualTo(B1);
    }

    @Test
    void withoutAPlacementItLevelsUpAndC2StaysC2() {
        assertThat(RoadmapRecommender.recommend(null, A2, List.of(), List.of(), null).rule()).isEqualTo(Rule.LEVEL_UP);
        assertThat(RoadmapRecommender.recommend(B2, C2, List.of(), List.of(), null).targetCefr()).isEqualTo(C2);
    }

    @Test
    void focusIsWeaknessesThenSurveySkillsWithoutDuplicates() {
        Recommendation recommendation = RoadmapRecommender.recommend(
                A2, B1, List.of(LISTENING, GRAMMAR), List.of(SPEAKING, LISTENING), 15);

        assertThat(recommendation.focusSkills()).containsExactly(LISTENING, GRAMMAR, SPEAKING);
    }
}
