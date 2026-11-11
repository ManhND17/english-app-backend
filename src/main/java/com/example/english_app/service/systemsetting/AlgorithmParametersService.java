package com.example.english_app.service.systemsetting;

import com.example.english_app.config.AdaptiveLearnerProperties;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Learner;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Placement;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Recommendation;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Sm2;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Weights;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.assessment.CatScoreCalculator;
import com.example.english_app.service.assessment.CatSessionService;
import com.example.english_app.service.gamification.SpacedRepetition;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.example.english_app.constant.MinigameConstants.FIRST_INTERVAL_DAYS;
import static com.example.english_app.constant.MinigameConstants.INITIAL_EASINESS;
import static com.example.english_app.constant.MinigameConstants.MASTERED_MIN_QUALITY;
import static com.example.english_app.constant.MinigameConstants.MASTERED_REPETITIONS;
import static com.example.english_app.constant.MinigameConstants.MAX_QUALITY;
import static com.example.english_app.constant.MinigameConstants.MIN_EASINESS;
import static com.example.english_app.constant.MinigameConstants.REMEMBERED_QUALITY;
import static com.example.english_app.constant.MinigameConstants.SECOND_INTERVAL_DAYS;

/** Reads the calibrated learning parameters straight from the code and configuration that use them. */
@Service
@RequiredArgsConstructor
public class AlgorithmParametersService {

    private static final int ROUND_QUESTIONS = 4;

    private final AdaptiveLearnerProperties learnerProperties;
    private final AdaptiveRecommendationProperties recommendationProperties;
    private final CatSessionService catSessionService;

    public AlgorithmParametersResponse parameters() {
        return new AlgorithmParametersResponse(sm2(), placement(), learner(), recommendation());
    }

    private static Sm2 sm2() {
        Map<String, Integer> byRating = new LinkedHashMap<>();
        for (ReviewRating rating : ReviewRating.values()) {
            byRating.put(rating.name(), SpacedRepetition.quality(rating));
        }
        Map<Integer, Integer> byRoundResult = new LinkedHashMap<>();
        for (int correct = 0; correct <= ROUND_QUESTIONS; correct++) {
            byRoundResult.put(correct, SpacedRepetition.qualityFromCorrectCount(correct));
        }
        return new Sm2(shortDecimal(INITIAL_EASINESS), shortDecimal(MIN_EASINESS), MAX_QUALITY, REMEMBERED_QUALITY, FIRST_INTERVAL_DAYS,
                SECOND_INTERVAL_DAYS, MASTERED_REPETITIONS, MASTERED_MIN_QUALITY, byRating, byRoundResult);
    }

    private Placement placement() {
        return new Placement(List.of(CatScoreCalculator.SKILL_BLUEPRINT), Arrays.asList(CefrLevel.values()),
                CatScoreCalculator.START_LEVEL, catSessionService.maxQuestions(TestPurpose.PLACEMENT),
                catSessionService.maxQuestions(TestPurpose.FINAL));
    }

    private Learner learner() {
        Map<String, Double> reliability = new LinkedHashMap<>();
        reliability.put("VOCABULARY_REVIEW", learnerProperties.getVocabularyReviewReliability());
        reliability.put("PRONUNCIATION", learnerProperties.getPronunciationReliability());
        reliability.put("SKILL_EXERCISE", learnerProperties.getSkillExerciseReliability());
        reliability.put("SPEAKING", learnerProperties.getSpeakingReliability());
        return new Learner(learnerProperties.getAlpha(), LearnerProfileService.RECENT_SCORE_WEIGHT,
                learnerProperties.getPlacementConfidence(), learnerProperties.getFinalTestConfidence(), reliability);
    }

    private Recommendation recommendation() {
        AdaptiveRecommendationProperties p = recommendationProperties;
        AdaptiveRecommendationProperties.Weights w = p.getWeights();
        return new Recommendation(p.getRulesVersion(), p.getDefaultBudgetMinutes(), p.getWeakPhonemeThreshold(),
                p.getAssignmentHorizonDays(), p.getMaxWeakPhonemes(), p.getRecentPracticeMinutes(),
                p.getRefreshAfterMinutes(), p.getMaxOverdueAssignments(), p.getClassSyllabusWords(),
                new Weights(w.getDueUrgency(), w.getWeakness(), w.getRoadmap(), w.getGoal(), w.getFreshness()));
    }

    /** A float constant widened to double shows digits it never had (1.3f becomes 1.2999999523…). */
    private static double shortDecimal(float value) {
        return Double.parseDouble(Float.toString(value));
    }
}
