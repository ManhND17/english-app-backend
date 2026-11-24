package com.example.english_app.service.adaptive.evaluation;

import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.config.AdaptiveKalmanProperties;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.adaptive.AhpRequest;
import com.example.english_app.dto.response.adaptive.evaluation.AhpResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse.EloGridPoint;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse.KalmanGridPoint;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse.Status;
import com.example.english_app.dto.response.adaptive.evaluation.RecommendationMetricsResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ReviewCalibrationResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.adaptive.recommendation.RecommendationLog;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.repository.adaptive.ModelEvaluationStore;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.EloAnswer;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.RatingOutcome;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.SkillScore;
import com.example.english_app.service.adaptive.evaluation.EloEvaluation.Params;
import com.example.english_app.service.adaptive.evaluation.KalmanEvaluation.Errors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The two admin checks of adaptive v2: model evaluation (§3.5) and review rating calibration (§2.6). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdaptiveEvaluationService {

    /** The latest share of the history held out for testing. */
    static final double TEST_SHARE = 0.2;
    /** Below this many test answers (or scores) the metrics are too noisy to choose parameters from. */
    static final int MIN_TEST_ANSWERS = 30;
    /** Below this many reviews a rating's recall rate is too noisy to act on. */
    static final int MIN_REVIEWS = 30;
    /** Rows read per check, newest first, so one request stays bounded. */
    private static final int MAX_ROWS = 200_000;
    private static final LocalDate ALL_TIME = LocalDate.of(2000, 1, 1);

    static final List<Double> STUDENT_ALPHAS = List.of(87.0, 120.0, 150.0, 174.0, 200.0, 250.0);
    static final List<Double> STUDENT_BETAS = List.of(0.0, 0.02, 0.05, 0.1);
    static final List<Double> PROCESS_NOISES = List.of(0.0, 0.25, 0.5, 1.0, 2.0, 4.0, 8.0);

    /** What the design (§2.6) expects at the next review of a word with each rating, in percent. */
    private static final Map<ReviewRating, int[]> TARGETS = Map.of(
            ReviewRating.HARD, new int[] {75, 85},
            ReviewRating.GOOD, new int[] {85, 95},
            ReviewRating.EASY, new int[] {95, 100});
    /** Hard words remembered more often than this: the "slow" threshold is too strict. */
    private static final double HARD_TOO_HIGH_PCT = 90;
    /** Easy words remembered less often than this: the "fast" threshold is too loose. */
    private static final double EASY_TOO_LOW_PCT = 90;
    private static final double SLOW_FACTOR_STEP = 0.5;
    private static final double FAST_FACTOR_STEP = 0.1;

    private final ModelEvaluationStore store;
    private final AdaptiveEloProperties eloProperties;
    private final AdaptiveKalmanProperties kalmanProperties;
    private final AdaptiveReviewProperties reviewProperties;
    private final AdaptiveRecommendationProperties recommendationProperties;

    /** {@code from}/{@code to} are dates, inclusive; null means all history and today. */
    public ModelEvaluationResponse modelEvaluation(LocalDate from, LocalDate to) {
        LocalDateTime start = start(from);
        LocalDateTime end = end(to);
        List<EloAnswer> answers = store.eloAnswers(start, end, MAX_ROWS);
        List<SkillScore> scores = store.skillScores(start, end, MAX_ROWS);
        List<ModelEvaluationResponse.Kalman> kalman = new ArrayList<>();
        for (String skill : List.of("PRONUNCIATION", "SPEAKING")) {
            kalman.add(kalman(skill, scores.stream().filter(score -> score.skill().equals(skill)).toList()));
        }
        return new ModelEvaluationResponse(start, end, LocalDateTime.now(AppTimeZone.ZONE), elo(answers), kalman);
    }

    ModelEvaluationResponse.Elo elo(List<EloAnswer> answers) {
        int testFrom = (int) Math.floor(answers.size() * (1 - TEST_SHARE));
        int testAnswers = answers.size() - testFrom;
        List<Double> anchors = eloProperties.getCefrAnchors();
        Params current = new Params(eloProperties.getStudentAlpha(), eloProperties.getStudentBeta(),
                eloProperties.getItemAlpha(), eloProperties.getItemBeta());
        Metrics currentMetrics = EloEvaluation.evaluate(answers, testFrom, current, anchors);
        Metrics itemMean = EloEvaluation.itemMean(answers, testFrom);
        Metrics studentMean = EloEvaluation.studentMean(answers, testFrom);

        Params best = current;
        Metrics bestMetrics = currentMetrics;
        List<EloGridPoint> grid = new ArrayList<>();
        for (double alpha : STUDENT_ALPHAS) {
            for (double beta : STUDENT_BETAS) {
                // The item rate keeps the configured ratio to the learner rate, so only the learner's is searched.
                Params params = new Params(alpha, beta, alpha * itemShare(), beta);
                Metrics metrics = EloEvaluation.evaluate(answers, testFrom, params, anchors);
                grid.add(new EloGridPoint(alpha, beta, metrics.logLoss(), metrics.auc()));
                if (better(metrics.logLoss(), bestMetrics.logLoss())) {
                    best = params;
                    bestMetrics = metrics;
                }
            }
        }
        boolean beats = currentMetrics.logLoss() != null && better(currentMetrics.logLoss(), itemMean.logLoss())
                && better(currentMetrics.logLoss(), studentMean.logLoss());
        return new ModelEvaluationResponse.Elo(testAnswers < MIN_TEST_ANSWERS ? Status.NOT_ENOUGH_DATA : Status.OK,
                answers.size(), testAnswers,
                (int) answers.stream().map(EloAnswer::studentId).distinct().count(),
                (int) answers.stream().map(EloAnswer::itemId).distinct().count(),
                current, currentMetrics, itemMean, studentMean, beats, best, bestMetrics, grid);
    }

    ModelEvaluationResponse.Kalman kalman(String skill, List<SkillScore> scores) {
        LocalDateTime cutoff = scores.isEmpty() ? LocalDateTime.MAX
                : scores.get(Math.min(scores.size() - 1, (int) Math.floor(scores.size() * (1 - TEST_SHARE)))).at();
        double initialVariance = kalmanProperties.getInitialVariance();
        double noise = skill.equals("SPEAKING") ? kalmanProperties.getSpeakingNoise()
                : kalmanProperties.getPronunciationNoise();
        double processNoise = kalmanProperties.getProcessNoisePerDay();
        Errors current = KalmanEvaluation.kalman(scores, cutoff, processNoise, noise, initialVariance);
        Errors movingAverage = KalmanEvaluation.movingAverage(scores, cutoff);
        Errors lastScore = KalmanEvaluation.lastScore(scores, cutoff);

        double bestNoise = processNoise;
        Errors best = current;
        List<KalmanGridPoint> grid = new ArrayList<>();
        for (double q : PROCESS_NOISES) {
            Errors errors = KalmanEvaluation.kalman(scores, cutoff, q, noise, initialVariance);
            grid.add(new KalmanGridPoint(q, errors.rmse()));
            if (better(errors.rmse(), best.rmse())) {
                bestNoise = q;
                best = errors;
            }
        }
        return new ModelEvaluationResponse.Kalman(skill,
                current.scores() < MIN_TEST_ANSWERS ? Status.NOT_ENOUGH_DATA : Status.OK,
                scores.size(), current.scores(),
                (int) scores.stream().map(SkillScore::studentId).distinct().count(),
                processNoise, noise, KalmanEvaluation.sameDayNoise(scores), current, movingAverage, lastScore,
                current.rmse() != null && better(current.rmse(), movingAverage.rmse()), bestNoise, best, grid);
    }

    public ReviewCalibrationResponse reviewCalibration(LocalDate from, LocalDate to) {
        LocalDateTime start = start(from);
        LocalDateTime end = end(to);
        Map<String, RatingOutcome> outcomes = store.ratingOutcomes(start, end).stream()
                .collect(Collectors.toMap(RatingOutcome::rating, Function.identity()));
        List<ReviewCalibrationResponse.Rating> ratings = new ArrayList<>();
        for (ReviewRating rating : List.of(ReviewRating.HARD, ReviewRating.GOOD, ReviewRating.EASY, ReviewRating.AGAIN)) {
            ratings.add(rating(rating, outcomes.get(rating.name())));
        }
        List<ReviewCalibrationResponse.RecallBin> bins = store.recallBins(start, end).stream()
                .sorted(Comparator.comparingInt(ModelEvaluationStore.RecallBin::fromPct))
                .map(bin -> new ReviewCalibrationResponse.RecallBin(bin.fromPct(), bin.toPct(), bin.reviews(),
                        bin.predictedRecall() == null ? null : round(bin.predictedRecall() * 100),
                        bin.reviews() == 0 ? null : round(100.0 * bin.remembered() / bin.reviews())))
                .toList();
        return new ReviewCalibrationResponse(start, end, reviewProperties.getSlowFactor(),
                reviewProperties.getFastFactor(), MIN_REVIEWS, ratings, bins);
    }

    ReviewCalibrationResponse.Rating rating(ReviewRating rating, RatingOutcome outcome) {
        int[] target = TARGETS.get(rating);
        long reviews = outcome == null ? 0 : outcome.reviews();
        Double recalled = reviews == 0 ? null : round(100.0 * outcome.recalledNext() / reviews);
        ReviewCalibrationResponse.Status status;
        if (reviews < MIN_REVIEWS || target == null) {
            status = reviews < MIN_REVIEWS ? ReviewCalibrationResponse.Status.NOT_ENOUGH_DATA
                    : ReviewCalibrationResponse.Status.OK;
        } else if (recalled < target[0]) {
            status = ReviewCalibrationResponse.Status.TOO_LOW;
        } else if (recalled > target[1]) {
            status = ReviewCalibrationResponse.Status.TOO_HIGH;
        } else {
            status = ReviewCalibrationResponse.Status.OK;
        }
        String suggestion = null;
        if (reviews >= MIN_REVIEWS && rating == ReviewRating.HARD && recalled > HARD_TOO_HIGH_PCT) {
            double slow = reviewProperties.getSlowFactor();
            suggestion = "Nới ngưỡng chậm: ADAPTIVE_REVIEW_SLOW_FACTOR %s → %s".formatted(slow, slow + SLOW_FACTOR_STEP);
        } else if (reviews >= MIN_REVIEWS && rating == ReviewRating.EASY && recalled < EASY_TOO_LOW_PCT) {
            double fast = reviewProperties.getFastFactor();
            suggestion = "Siết ngưỡng nhanh: ADAPTIVE_REVIEW_FAST_FACTOR %s → %s"
                    .formatted(fast, round(fast - FAST_FACTOR_STEP));
        }
        return new ReviewCalibrationResponse.Rating(rating, reviews, recalled,
                outcome == null || outcome.predictedRecall() == null ? null : round(outcome.predictedRecall() * 100),
                outcome == null || outcome.averageGapDays() == null ? null : round(outcome.averageGapDays()),
                target == null ? null : target[0], target == null ? null : target[1], status, suggestion);
    }

    public RecommendationMetricsResponse recommendationMetrics(LocalDate from, LocalDate to) {
        LocalDateTime start = start(from);
        LocalDateTime end = end(to);
        LocalDateTime today = LocalDate.now(AppTimeZone.ZONE).atStartOfDay();
        List<ModelEvaluationStore.RecommendationOutcome> rows = store.recommendationOutcomes(start, end, today);
        RecommendationMetricsResponse.Outcome overall = rows.stream().filter(row -> row.type() == null)
                .findFirst().map(AdaptiveEvaluationService::outcome)
                .orElse(new RecommendationMetricsResponse.Outcome(null, 0, null, null, null, null));
        List<RecommendationMetricsResponse.Outcome> byType = rows.stream().filter(row -> row.type() != null)
                .map(AdaptiveEvaluationService::outcome).toList();
        List<RecommendationMetricsResponse.FitBucket> fit = store.fitOutcomes(start, end).stream()
                .map(row -> new RecommendationMetricsResponse.FitBucket(row.bucket() * 10, row.bucket() * 10 + 10,
                        row.shown(), pct(row.completed(), row.shown()),
                        row.averageGain() == null ? null : round(row.averageGain())))
                .toList();
        return new RecommendationMetricsResponse(start, end, RecommendationLog.ALGORITHM_VERSION,
                recommendationProperties.getTargetCorrect(), overall, byType, fit);
    }

    static final List<String> AHP_CRITERIA = List.of("NEED", "GOAL", "ROADMAP", "DEADLINE");

    /** Teachers' pairwise judgements to criterion weights and the plan's priority weights (relative to NEED). */
    public AhpResponse ahp(AhpRequest request) {
        int size = AHP_CRITERIA.size();
        List<double[][]> matrices = new ArrayList<>();
        for (List<List<Double>> rows : request.matrices()) {
            if (rows == null || rows.stream().anyMatch(row -> row == null || row.stream().anyMatch(v -> v == null))) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "AHP matrices must not contain empty values");
            }
            matrices.add(rows.stream().map(row -> row.stream().mapToDouble(Double::doubleValue).toArray())
                    .toArray(double[][]::new));
        }
        Ahp.Result result;
        try {
            result = Ahp.compute(matrices, size);
        } catch (IllegalArgumentException invalid) {
            throw new AppException(ErrorCode.INVALID_REQUEST, invalid.getMessage());
        }
        Map<String, Double> weights = new LinkedHashMap<>();
        Map<String, Double> priority = new LinkedHashMap<>();
        Map<String, String> configuration = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            weights.put(AHP_CRITERIA.get(i), round4(result.weights()[i]));
            if (i > 0) {
                double relative = round4(result.weights()[i] / result.weights()[0]);
                priority.put(AHP_CRITERIA.get(i).toLowerCase(Locale.ROOT), relative);
                configuration.put("ADAPTIVE_RECOMMENDATION_PRIORITY_" + AHP_CRITERIA.get(i), String.valueOf(relative));
            }
        }
        return new AhpResponse(AHP_CRITERIA, matrices.size(), weights, round4(result.lambdaMax()),
                round4(result.consistencyIndex()), round4(result.consistencyRatio()), result.consistent(),
                result.judgeConsistencyRatios().stream().map(AdaptiveEvaluationService::round4).toList(), priority,
                result.consistent() ? configuration : Map.of());
    }

    private static RecommendationMetricsResponse.Outcome outcome(ModelEvaluationStore.RecommendationOutcome row) {
        return new RecommendationMetricsResponse.Outcome(row.type(), row.shown(), pct(row.started(), row.shown()),
                pct(row.completed(), row.shown()),
                row.averageReward() == null ? null : round4(row.averageReward()),
                row.averageGain() == null ? null : round(row.averageGain()));
    }

    private static Double pct(long part, long whole) {
        return whole == 0 ? null : round(100.0 * part / whole);
    }

    private static double round4(double value) {
        return Math.round(value * 10000) / 10000.0;
    }

    private double itemShare() {
        return eloProperties.getItemAlpha() / eloProperties.getStudentAlpha();
    }

    /** Lower is better; a missing value never wins. */
    private static boolean better(Double candidate, Double incumbent) {
        return candidate != null && (incumbent == null || candidate < incumbent);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static LocalDateTime start(LocalDate from) {
        return (from == null ? ALL_TIME : from).atStartOfDay();
    }

    private static LocalDateTime end(LocalDate to) {
        return (to == null ? LocalDate.now(AppTimeZone.ZONE) : to).plusDays(1).atStartOfDay();
    }
}
