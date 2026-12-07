package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationPriority;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RecommendationScorerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private RecommendationScorer scorer;

    @BeforeEach
    void setUp() {
        scorer = new RecommendationScorer(new AdaptiveRecommendationProperties());
    }

    @Test
    void urgentAssignmentsAreKeptEvenWhenTheyExceedBudget() {
        TodayPlanCandidate overdue = candidate(
                TodayPlanItemType.ASSIGNMENT, LearnerSkill.SPEAKING, 8,
                RecommendationPriority.P0, 1, 1, 1L);
        TodayPlanCandidate dueSoon = candidate(
                TodayPlanItemType.ASSIGNMENT, LearnerSkill.VOCABULARY, 5,
                RecommendationPriority.P1, 1, 1, 2L);

        List<TodayPlanCandidate> selected = scorer.select(List.of(dueSoon, overdue), 5, false);

        assertThat(selected).containsExactly(overdue, dueSoon);
        assertThat(selected.stream().mapToInt(TodayPlanCandidate::estimatedMinutes).sum()).isEqualTo(13);
    }

    @Test
    void regularPlanStaysWithinBudgetAndPrefersSkillDiversity() {
        TodayPlanCandidate vocabulary = candidate(
                TodayPlanItemType.VOCABULARY_REVIEW, LearnerSkill.VOCABULARY, 5,
                null, 1, 0.9, 1L);
        TodayPlanCandidate pronunciation = candidate(
                TodayPlanItemType.PRONUNCIATION, LearnerSkill.PRONUNCIATION, 3,
                null, 0.2, 0.8, 2L);
        TodayPlanCandidate vocabularyTopic = candidate(
                TodayPlanItemType.VOCABULARY_TOPIC, LearnerSkill.VOCABULARY, 5,
                null, 0.8, 0.8, 3L);

        List<TodayPlanCandidate> selected = scorer.select(
                List.of(vocabulary, vocabularyTopic, pronunciation), 8, false);

        assertThat(selected).contains(vocabulary, pronunciation);
        assertThat(selected).doesNotContain(vocabularyTopic);
        assertThat(selected.stream().mapToInt(TodayPlanCandidate::estimatedMinutes).sum())
                .isLessThanOrEqualTo(8);
        assertThat(selected).extracting(TodayPlanCandidate::skill)
                .containsExactlyInAnyOrder(LearnerSkill.VOCABULARY, LearnerSkill.PRONUNCIATION);
    }

    @Test
    void aMasteredContentIsWorthNothingWhateverItsPriority() {
        TodayPlanCandidate mastered = candidate(TodayPlanItemType.ROADMAP_MODULE, LearnerSkill.READING, 5, null,
                new RecommendationFeatures(0, 1, null, null, true, true, null), 1L);

        assertThat(scorer.breakdown(mastered).value()).isZero();
    }

    @Test
    void anActivityNearTheEightyFivePercentRuleIsWorthMoreThanOneTooHard() {
        TodayPlanCandidate fitting = candidate(TodayPlanItemType.SKILL_EXERCISE, LearnerSkill.GRAMMAR, 5, null,
                new RecommendationFeatures(0.5, 1, 0.85, null, false, false, null), 1L);
        TodayPlanCandidate tooHard = candidate(TodayPlanItemType.SKILL_EXERCISE, LearnerSkill.GRAMMAR, 5, null,
                new RecommendationFeatures(0.8, 1, 0.2, null, false, false, null), 2L);

        assertThat(scorer.breakdown(fitting).fit()).isEqualTo(1.0);
        assertThat(scorer.breakdown(tooHard).fit()).isLessThan(0.01);
        assertThat(scorer.score(fitting)).isGreaterThan(scorer.score(tooHard));
    }

    @Test
    void practisedAnHourAgoWaitsAndGoalRoadmapAndDeadlineRaiseThePriority() {
        TodayPlanCandidate recent = candidate(TodayPlanItemType.SKILL_EXERCISE, LearnerSkill.GRAMMAR, 5, null,
                new RecommendationFeatures(0.5, 1, null, 1.0, false, false, null), 1L);
        TodayPlanCandidate prioritised = candidate(TodayPlanItemType.ASSIGNMENT, LearnerSkill.GRAMMAR, 5, null,
                new RecommendationFeatures(0.5, 1, null, null, true, true, 36.0), 2L);

        assertThat(scorer.breakdown(recent).spacing()).isEqualTo(1.0 / 24);
        assertThat(scorer.breakdown(prioritised).priority()).isEqualTo(1 + 1 + 1 + 0.5);
        assertThat(scorer.breakdown(prioritised).density()).isEqualTo(0.5 * 3.5 / 5);
    }

    @Test
    void aSecondItemOfTheSameSkillGivesWayToAnotherSkill() {
        TodayPlanCandidate grammarA = candidate(TodayPlanItemType.SKILL_EXERCISE, LearnerSkill.GRAMMAR, 5, null,
                new RecommendationFeatures(0.6, 1, null, null, false, false, null), 1L);
        TodayPlanCandidate grammarB = candidate(TodayPlanItemType.ASSIGNMENT, LearnerSkill.GRAMMAR, 5, null,
                new RecommendationFeatures(0.55, 1, null, null, false, false, null), 2L);
        TodayPlanCandidate listening = candidate(TodayPlanItemType.SKILL_EXERCISE, LearnerSkill.LISTENING, 5, null,
                new RecommendationFeatures(0.45, 1, null, null, false, false, null), 3L);
        TodayPlanCandidate reading = candidate(TodayPlanItemType.VOCABULARY_TOPIC, LearnerSkill.READING, 5, null,
                new RecommendationFeatures(0.4, 1, null, null, false, false, null), 4L);

        // Without diversity: grammar A, grammar B (0.55), listening. With it, grammar B is worth 0.55 x 0.7 < 0.4.
        assertThat(scorer.select(List.of(grammarA, grammarB, listening, reading), 15, false))
                .containsExactly(grammarA, listening, reading);
    }

    @Test
    void lessonsAlreadyGivenTodayAreAllKeptBeyondTheBudgetAndTypeCap() {
        TodayPlanCandidate words = lesson(LearnerSkill.VOCABULARY, 3, 1L);
        TodayPlanCandidate phonemes = lesson(LearnerSkill.PRONUNCIATION, 3, 2L);
        TodayPlanCandidate speaking = lesson(LearnerSkill.SPEAKING, 8, 3L);
        TodayPlanCandidate weakPhoneme = candidate(
                TodayPlanItemType.PRONUNCIATION, LearnerSkill.PRONUNCIATION, 3, null, 0, 0.9, 4L);

        assertThat(scorer.select(List.of(weakPhoneme, words, phonemes, speaking), 10, true))
                .containsExactly(words, phonemes, speaking);
    }

    @Test
    void theRoadmapDayIsCutToTheBudgetAndTheRestWaits() {
        TodayPlanCandidate words = lesson(LearnerSkill.VOCABULARY, 3, 1L);
        TodayPlanCandidate speaking = lesson(LearnerSkill.SPEAKING, 8, 2L);
        TodayPlanCandidate phonemes = lesson(LearnerSkill.PRONUNCIATION, 4, 3L);

        List<TodayPlanCandidate> selected = scorer.select(List.of(words, speaking, phonemes), 10, false);

        assertThat(selected).containsExactly(words, phonemes);
    }

    @Test
    void theFirstLessonComesEvenWhenItAloneExceedsTheBudget() {
        TodayPlanCandidate speaking = lesson(LearnerSkill.SPEAKING, 8, 1L);
        TodayPlanCandidate words = lesson(LearnerSkill.VOCABULARY, 3, 2L);

        assertThat(scorer.select(List.of(speaking, words), 5, false)).containsExactly(speaking);
    }

    @Test
    void aStuckLearnerAlsoGetsTheFirstLessonOfTheNextDay() {
        TodayPlanCandidate stuck = lesson(LearnerSkill.PRONUNCIATION, 4, 1L);
        TodayPlanCandidate next = withStalledDay(lesson(LearnerSkill.VOCABULARY, 3, 2L));
        TodayPlanCandidate nextSpeaking = withStalledDay(lesson(LearnerSkill.SPEAKING, 8, 3L));

        assertThat(scorer.select(List.of(next, nextSpeaking, stuck), 5, false)).containsExactly(stuck, next);
    }

    @Test
    void theDueWordReviewKeepsItsPlaceBesideTheRoadmap() {
        TodayPlanCandidate words = lesson(LearnerSkill.VOCABULARY, 3, 1L);
        TodayPlanCandidate phonemes = lesson(LearnerSkill.PRONUNCIATION, 4, 2L);
        TodayPlanCandidate review = new TodayPlanCandidate(TodayPlanItemType.VOCABULARY_REVIEW, "Review", null,
                LearnerSkill.VOCABULARY, objectMapper.createObjectNode().put("mode", "DUE"),
                objectMapper.createObjectNode().put("route", "VOCABULARY_REVIEW"), RecommendationReasonCode.SRS_DUE,
                objectMapper.createObjectNode(), null, 3, 0, 12, objectMapper.createObjectNode(),
                new RecommendationFeatures(0.1, 1, null, null, false, false, null), null);

        assertThat(scorer.select(List.of(words, phonemes, review), 7, false)).containsExactly(words, review);
    }

    private TodayPlanCandidate lesson(LearnerSkill skill, int minutes, long targetId) {
        return candidate(TodayPlanItemType.ROADMAP_MODULE, skill, minutes, null,
                new RecommendationFeatures(0.1, 1, null, null, false, true, null), targetId);
    }

    private TodayPlanCandidate withStalledDay(TodayPlanCandidate lesson) {
        return new TodayPlanCandidate(lesson.type(), lesson.title(), lesson.description(), lesson.skill(),
                lesson.target(),
                lesson.navigation(), lesson.reasonCode(), objectMapper.createObjectNode().put("stalledDay", 3),
                lesson.priority(), lesson.estimatedMinutes(), lesson.completedUnits(), lesson.totalUnits(),
                lesson.sourceSnapshot(), lesson.features(), lesson.deadline());
    }

    @Test
    void duplicateTargetIsReturnedOnlyOnce() {
        TodayPlanCandidate lower = candidate(
                TodayPlanItemType.PRONUNCIATION, LearnerSkill.PRONUNCIATION, 3,
                null, 0, 0.2, 9L);
        TodayPlanCandidate higher = candidate(
                TodayPlanItemType.PRONUNCIATION, LearnerSkill.PRONUNCIATION, 3,
                null, 0, 0.9, 9L);

        assertThat(scorer.select(List.of(lower, higher), 10, false)).containsExactly(higher);
    }

    private TodayPlanCandidate candidate(
            TodayPlanItemType type,
            LearnerSkill skill,
            int minutes,
            RecommendationPriority priority,
            double unused,
            double need,
            long targetId) {
        return candidate(type, skill, minutes, priority,
                new RecommendationFeatures(need, 1, null, null, false, false, null), targetId);
    }

    private TodayPlanCandidate candidate(TodayPlanItemType type, LearnerSkill skill, int minutes,
                                         RecommendationPriority priority, RecommendationFeatures features,
                                         long targetId) {
        return new TodayPlanCandidate(
                type,
                type.name(),
                null,
                skill,
                objectMapper.createObjectNode().put("id", targetId),
                objectMapper.createObjectNode().put("route", type.name()),
                RecommendationReasonCode.WEAK_SKILL,
                objectMapper.createObjectNode(),
                priority,
                minutes,
                0,
                1,
                objectMapper.createObjectNode(),
                features,
                priority == null ? null : LocalDateTime.now().plusHours(1));
    }
}
