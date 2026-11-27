package com.example.english_app.service.systemsetting;

import com.example.english_app.config.AdaptiveAssessmentProperties;
import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveKalmanProperties;
import com.example.english_app.config.AdaptiveLearnerProperties;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Fsrs;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Learner;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Placement;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.Recommendation;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.VocabularyReview;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse.PriorityWeights;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.service.adaptive.recommendation.RecommendationLog;
import com.example.english_app.service.adaptive.model.WordMemory;
import com.example.english_app.service.assessment.CatScoreCalculator;
import com.example.english_app.service.assessment.CatSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the calibrated learning parameters straight from the code and configuration that use them. */
@Service
@RequiredArgsConstructor
public class AlgorithmParametersService {

    private final AdaptiveLearnerProperties learnerProperties;
    private final AdaptiveRecommendationProperties recommendationProperties;
    private final AdaptiveFsrsProperties fsrsProperties;
    private final AdaptiveReviewProperties reviewProperties;
    private final AdaptiveEloProperties eloProperties;
    private final AdaptiveKalmanProperties kalmanProperties;
    private final AdaptiveAssessmentProperties assessmentProperties;
    private final CatSessionService catSessionService;

    public AlgorithmParametersResponse parameters() {
        return new AlgorithmParametersResponse(fsrs(), vocabularyReview(), placement(), learner(), recommendation());
    }

    private Fsrs fsrs() {
        Map<String, Integer> gradeByRating = new LinkedHashMap<>();
        for (ReviewRating rating : ReviewRating.values()) {
            gradeByRating.put(rating.name(), WordMemory.grade(rating));
        }
        return new Fsrs(fsrsProperties.getDesiredRetention(), fsrsProperties.getMaximumIntervalDays(),
                Arrays.stream(fsrsProperties.getWeights()).boxed().toList(), gradeByRating);
    }

    private VocabularyReview vocabularyReview() {
        AdaptiveReviewProperties r = reviewProperties;
        return new VocabularyReview(r.getSessionWords(), r.getLowRecall(), r.getHighRecall(), r.getSlowFactor(),
                r.getFastFactor(), r.getLearningStabilityDays(), r.getMasteredStabilityDays(),
                r.getProficientStabilityDays(), r.getMasteredSpacingDays(), r.getRequiredTypedCorrect(),
                r.getRequiredUsageCorrect());
    }

    private Placement placement() {
        AdaptiveAssessmentProperties cat = assessmentProperties;
        int gridPoints = (int) Math.floor((cat.getGridMax() - cat.getGridMin()) / cat.getGridStep() + 1e-9) + 1;
        return new Placement(List.of(CatScoreCalculator.SKILL_BLUEPRINT), Arrays.asList(CefrLevel.values()),
                CatScoreCalculator.START_LEVEL, catSessionService.maxQuestions(TestPurpose.PLACEMENT),
                catSessionService.maxQuestions(TestPurpose.FINAL), cat.version(),
                List.copyOf(CatScoreCalculator.IRT_SKILLS), cat.getPriorMean(), cat.getPriorSd(), cat.getGridMin(),
                cat.getGridMax(), cat.getGridStep(), gridPoints);
    }

    private Learner learner() {
        return new Learner(learnerProperties.getPlacementConfidence(), learnerProperties.getFinalTestConfidence(),
                eloProperties.getStudentAlpha(), eloProperties.getStudentBeta(), eloProperties.getItemAlpha(),
                eloProperties.getItemBeta(), eloProperties.getCefrAnchors(), kalmanProperties.getInitialVariance(),
                kalmanProperties.getProcessNoisePerDay(), kalmanProperties.getPronunciationNoise(),
                kalmanProperties.getSpeakingNoise());
    }

    private Recommendation recommendation() {
        AdaptiveRecommendationProperties p = recommendationProperties;
        AdaptiveRecommendationProperties.Priority w = p.getPriority();
        Map<String, Double> effect = new LinkedHashMap<>();
        for (TodayPlanItemType type : TodayPlanItemType.values()) {
            effect.put(type.name(), p.getEffect().getOrDefault(type, 1.0));
        }
        return new Recommendation(p.getRulesVersion(), RecommendationLog.ALGORITHM_VERSION,
                p.getDefaultBudgetMinutes(), p.getWeakPhonemeThreshold(), p.getAssignmentHorizonDays(),
                p.getMaxWeakPhonemes(), p.getRecentPracticeMinutes(), p.getRefreshAfterMinutes(),
                p.getMaxOverdueAssignments(), p.getCourseSyllabusWords(), p.getTargetCorrect(), p.getFitWidth(),
                p.getSpacingHours(), p.getDeadlineHours(), p.getDiversityFactor(),
                new PriorityWeights(w.getGoal(), w.getRoadmap(), w.getDeadline()), effect);
    }
}
