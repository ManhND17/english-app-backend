package com.example.english_app.service.adaptive.learner;

import com.example.english_app.config.AdaptiveAssessmentProperties;
import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.config.AdaptiveKalmanProperties;
import com.example.english_app.entity.adaptive.ItemDifficulty;
import com.example.english_app.entity.adaptive.KnowledgeState;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.KnowledgeComponentType;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.MasteryModel;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseAttemptAnswer;
import com.example.english_app.repository.adaptive.ItemDifficultyRepository;
import com.example.english_app.repository.adaptive.KnowledgeStateRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptAnswerRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.service.adaptive.model.Elo;
import com.example.english_app.service.adaptive.model.Kalman;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Skill mastery from the v2 models (adaptive v2 §3): Elo for grammar, reading and listening, average FSRS recall for
 * vocabulary, a Kalman filter for pronunciation and speaking. Writes the estimate into the skill state.
 */
@Component
@RequiredArgsConstructor
public class SkillMasteryModels {

    /** Answers at which an Elo or FSRS estimate is trusted half way (confidence = n / (n + this)). */
    static final double CONFIDENCE_HALF_ANSWERS = 20;
    private static final CefrLevel DEFAULT_LEVEL = CefrLevel.B1;

    private final KnowledgeStateRepository knowledgeRepository;
    private final ItemDifficultyRepository difficultyRepository;
    private final SkillExerciseAttemptAnswerRepository answerRepository;
    private final GrammarPointRepository grammarPointRepository;
    private final StudentVocabularyProgressRepository vocabularyProgressRepository;
    private final AdaptiveEloProperties elo;
    private final AdaptiveKalmanProperties kalman;
    private final AdaptiveAssessmentProperties assessment;

    /** Updates Elo with every graded answer of the attempt, then the mastery of the exercise's skill. */
    public void applyExerciseAttempt(LearnerSkillState state, Long attemptId, LocalDateTime occurredAt) {
        List<SkillExerciseAttemptAnswer> answers = answerRepository.findByIdAttemptId(attemptId).stream()
                .filter(answer -> answer.getCorrect() != null && answer.getItem() != null)
                .toList();
        for (SkillExerciseAttemptAnswer answer : answers) {
            SkillExercise exercise = answer.getItem().getExercise();
            KnowledgeState ability = ability(state, exercise, occurredAt);
            ItemDifficulty difficulty = difficultyRepository.findById(answer.getItem().getId())
                    .orElseGet(() -> ItemDifficulty.builder()
                            .itemId(answer.getItem().getId())
                            .rating(rating(anchor(exercise.getCefrLevel())))
                            .answerCount(0)
                            .build());
            Elo.Result result = Elo.update(ability.getRating().doubleValue(), ability.getAnswerCount(),
                    difficulty.getRating().doubleValue(), difficulty.getAnswerCount(),
                    Boolean.TRUE.equals(answer.getCorrect()),
                    elo.getStudentAlpha(), elo.getStudentBeta(), elo.getItemAlpha(), elo.getItemBeta());
            ability.setRating(rating(result.ability()));
            ability.setAnswerCount(ability.getAnswerCount() + 1);
            ability.setLastAnsweredAt(occurredAt);
            ability.setUpdatedAt(LocalDateTime.now());
            knowledgeRepository.save(ability);
            difficulty.setRating(rating(result.difficulty()));
            difficulty.setAnswerCount(difficulty.getAnswerCount() + 1);
            difficulty.setUpdatedAt(LocalDateTime.now());
            difficultyRepository.save(difficulty);
        }
        refreshEloMastery(state);
    }

    /**
     * Grammar: answer-weighted mean over its grammar points, each judged against a question at the point's own
     * level. Reading and listening: one rating judged against a question at the learner's level of the skill.
     */
    void refreshEloMastery(LearnerSkillState state) {
        double weighted = 0;
        int answers = 0;
        if (state.getSkill() == LearnerSkill.GRAMMAR) {
            List<KnowledgeState> points = knowledgeRepository.findByStudentIdAndKcType(state.getStudentId(),
                    KnowledgeComponentType.GRAMMAR_POINT);
            Map<String, GrammarPoint> byCode = grammarPointRepository.findAll().stream()
                    .collect(Collectors.toMap(GrammarPoint::getCode, Function.identity(), (a, b) -> a));
            for (KnowledgeState point : points) {
                GrammarPoint grammarPoint = byCode.get(point.getKcKey());
                CefrLevel level = grammarPoint != null && grammarPoint.getCefrLevel() != null
                        ? grammarPoint.getCefrLevel() : levelOf(state);
                weighted += masteryPercent(point, level) * point.getAnswerCount();
                answers += point.getAnswerCount();
            }
        }
        KnowledgeState skill = knowledgeRepository.findByStudentIdAndKcTypeAndKcKey(state.getStudentId(),
                KnowledgeComponentType.SKILL, state.getSkill().name()).orElse(null);
        if (skill != null && skill.getAnswerCount() > 0) {
            weighted += masteryPercent(skill, levelOf(state)) * skill.getAnswerCount();
            answers += skill.getAnswerCount();
        }
        if (answers == 0) {
            return;
        }
        state.setMastery(percent(weighted / answers));
        state.setConfidence(confidence(answers));
        state.setModel(MasteryModel.ELO);
    }

    /** Vocabulary mastery is the average recall of the words reviewed so far. */
    public void refreshVocabularyMastery(LearnerSkillState state, LocalDateTime now) {
        StudentVocabularyProgressRepository.RecallSummary summary =
                vocabularyProgressRepository.summarizeRecall(state.getStudentId(), now);
        if (summary == null || summary.getWords() == null || summary.getWords() == 0) {
            return;
        }
        state.setMastery(percent(summary.getAverageRecall() * 100));
        state.setConfidence(confidence(summary.getWords()));
        state.setModel(MasteryModel.FSRS);
    }

    /** Pronunciation and speaking: one Kalman step with the new score. */
    public void applyScore(LearnerSkillState state, double score, LocalDateTime occurredAt) {
        double initialVariance = kalman.getInitialVariance();
        Kalman.Estimate prior = state.getMastery() == null
                ? new Kalman.Estimate(score, initialVariance)
                : new Kalman.Estimate(state.getMastery().doubleValue(),
                        state.getEstimateVariance() == null ? initialVariance
                                : state.getEstimateVariance().doubleValue());
        double elapsedDays = state.getLastPracticedAt() == null || occurredAt == null ? 0
                : Math.max(0, Duration.between(state.getLastPracticedAt(), occurredAt).toMinutes() / 1440.0);
        Kalman.Estimate predicted = Kalman.predict(prior, kalman.getProcessNoisePerDay(), elapsedDays);
        double noise = state.getSkill() == LearnerSkill.SPEAKING
                ? kalman.getSpeakingNoise() : kalman.getPronunciationNoise();
        Kalman.Estimate posterior = Kalman.update(predicted, score, noise);
        state.setMastery(percent(posterior.mean()));
        state.setEstimateVariance(BigDecimal.valueOf(posterior.variance()).setScale(2, RoundingMode.HALF_UP));
        state.setConfidence(BigDecimal.valueOf(Math.max(0, Math.min(1, 1 - posterior.variance() / initialVariance)))
                .setScale(3, RoundingMode.HALF_UP));
        state.setModel(MasteryModel.KALMAN);
    }

    /**
     * Mastery 0-100 from a Bayesian test ability: the chance of answering right at the skill's CEFR level, the same
     * definition as the Elo mastery of practice.
     */
    public double assessmentMastery(double ability, CefrLevel level) {
        return 100 * Elo.expected(ability, anchor(level));
    }

    /** Confidence of a test estimate: how much of the prior uncertainty the answers removed. */
    public double assessmentConfidence(double sd) {
        return Math.max(0, Math.min(1, 1 - sd / assessment.getPriorSd()));
    }

    /**
     * Starts the Elo ability of a skill (its SKILL component) from a Bayesian test, so practice continues from it
     * instead of from the CEFR anchor. An ability already built from practice answers is kept.
     */
    public void seedSkillAbility(Long studentId, LearnerSkill skill, double ability, int answered, LocalDateTime at) {
        if (skill != LearnerSkill.GRAMMAR && skill != LearnerSkill.READING && skill != LearnerSkill.LISTENING) return;
        KnowledgeState state = knowledgeRepository.findByStudentIdAndKcTypeAndKcKey(studentId,
                KnowledgeComponentType.SKILL, skill.name()).orElse(null);
        if (state != null && state.getAnswerCount() > 0) return;
        if (state == null) {
            state = KnowledgeState.builder()
                    .studentId(studentId)
                    .kcType(KnowledgeComponentType.SKILL)
                    .kcKey(skill.name())
                    .model(MasteryModel.ELO)
                    .build();
        }
        state.setRating(rating(ability));
        state.setAnswerCount(Math.max(0, answered));
        state.setLastAnsweredAt(at);
        state.setUpdatedAt(LocalDateTime.now());
        knowledgeRepository.save(state);
    }

    /** Pronunciation: the test's average score starts the Kalman filter with the noise of that many scores. */
    public void seedKalman(LearnerSkillState state, int answered) {
        if (state.getEstimateVariance() != null || answered <= 0) return;
        state.setEstimateVariance(BigDecimal.valueOf(kalman.getPronunciationNoise() / answered)
                .setScale(2, RoundingMode.HALF_UP));
        state.setModel(MasteryModel.KALMAN);
    }

    /** Standard deviation of a Kalman estimate, used as the trend threshold. */
    public static double standardDeviation(LearnerSkillState state) {
        return state.getEstimateVariance() == null ? 0 : Math.sqrt(state.getEstimateVariance().doubleValue());
    }

    private KnowledgeState ability(LearnerSkillState state, SkillExercise exercise, LocalDateTime occurredAt) {
        GrammarPoint grammarPoint = exercise.getGrammarPoint();
        KnowledgeComponentType type = grammarPoint != null
                ? KnowledgeComponentType.GRAMMAR_POINT : KnowledgeComponentType.SKILL;
        String key = grammarPoint != null ? grammarPoint.getCode() : state.getSkill().name();
        return knowledgeRepository.findByStudentIdAndKcTypeAndKcKey(state.getStudentId(), type, key)
                .orElseGet(() -> KnowledgeState.builder()
                        .studentId(state.getStudentId())
                        .kcType(type)
                        .kcKey(key)
                        .model(MasteryModel.ELO)
                        .rating(rating(anchor(levelOf(state))))
                        .answerCount(0)
                        .lastAnsweredAt(occurredAt)
                        .updatedAt(LocalDateTime.now())
                        .build());
    }

    private double masteryPercent(KnowledgeState ability, CefrLevel level) {
        return 100 * Elo.expected(ability.getRating().doubleValue(), anchor(level));
    }

    private double anchor(CefrLevel level) {
        return elo.getCefrAnchors().get((level == null ? DEFAULT_LEVEL : level).ordinal());
    }

    private static CefrLevel levelOf(LearnerSkillState state) {
        return state.getCefrLevel() == null ? DEFAULT_LEVEL : state.getCefrLevel();
    }

    private static BigDecimal confidence(long answers) {
        return BigDecimal.valueOf(answers / (answers + CONFIDENCE_HALF_ANSWERS)).setScale(3, RoundingMode.HALF_UP);
    }

    private static BigDecimal rating(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal percent(double value) {
        return BigDecimal.valueOf(Math.max(0, Math.min(100, value))).setScale(2, RoundingMode.HALF_UP);
    }
}
