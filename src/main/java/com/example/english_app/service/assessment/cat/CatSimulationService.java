package com.example.english_app.service.assessment.cat;

import com.example.english_app.config.AdaptiveAssessmentProperties;
import com.example.english_app.dto.response.adaptive.evaluation.CatSimulationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.question.Question;
import com.example.english_app.repository.question.QuestionRepository;
import com.example.english_app.service.assessment.CatScoreCalculator;
import com.example.english_app.service.assessment.CatSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runs the staircase / Bayesian comparison on the real question bank (adaptive testing v2 §5, step 6). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatSimulationService {

    public static final int MAX_LEARNERS = 5000;
    /** Questions per level of the synthetic bank used for a skill whose real bank is too small. */
    private static final int SYNTHETIC_PER_LEVEL = 8;
    /** No session has this id, so the candidate query returns the whole bank of a skill. */
    private static final long NO_SESSION = -1L;

    static final List<CatSimulation.Scenario> SCENARIOS = List.of(
            new CatSimulation.Scenario("IDEAL", "Đúng giả định 1PL", 0, 0),
            new CatSimulation.Scenario("GUESSING", "Có đoán đáp án (25%)", 0.25, 0),
            new CatSimulation.Scenario("MISLABELED", "Độ khó gắn sai (±75 điểm)", 0, 75),
            new CatSimulation.Scenario("BOTH", "Cả hai", 0.25, 75));

    private final QuestionRepository questionRepository;
    private final CatScoreCalculator scoreCalculator;
    private final CatSessionService sessionService;
    private final AdaptiveAssessmentProperties properties;

    public CatSimulationResponse simulate(TestPurpose purpose, int learners, long seed) {
        int count = Math.max(1, Math.min(MAX_LEARNERS, learners));
        int itemsPerSkill = sessionService.maxQuestions(purpose) / CatScoreCalculator.SKILL_BLUEPRINT.length;
        List<Double> anchors = scoreCalculator.anchors();
        Map<String, Integer> bankSizes = new LinkedHashMap<>();
        List<String> synthetic = new ArrayList<>();
        Map<Skill, List<CatSimulation.Item>> banks = new EnumMap<>(Skill.class);
        for (Skill skill : CatScoreCalculator.IRT_SKILLS) {
            List<CatSimulation.Item> bank = new ArrayList<>();
            for (Question question : questionRepository.findCatCandidates(NO_SESSION, skill.name())) {
                bank.add(new CatSimulation.Item(scoreCalculator.difficulty(question),
                        (question.getCefrLevel() == null ? CefrLevel.A2 : question.getCefrLevel()).ordinal()));
            }
            bankSizes.put(skill.name(), bank.size());
            if (bank.size() < itemsPerSkill * 2) {
                bank = syntheticBank(anchors);
                synthetic.add(skill.name());
            }
            banks.put(skill, bank);
        }

        List<CatSimulationResponse.ScenarioResult> results = new ArrayList<>();
        for (CatSimulation.Scenario scenario : SCENARIOS) {
            List<CatSimulation.Result> perSkill = new ArrayList<>();
            long skillSeed = seed;
            for (Skill skill : CatScoreCalculator.IRT_SKILLS) {
                perSkill.add(CatSimulation.run(banks.get(skill), itemsPerSkill, count, skillSeed++, scenario,
                        scoreCalculator.cat(), properties.getPriorMean(), properties.getPriorSd(), anchors,
                        CatScoreCalculator.START_LEVEL.ordinal()));
            }
            results.add(new CatSimulationResponse.ScenarioResult(scenario.key(), scenario.label(), scenario.guessing(),
                    scenario.difficultyNoise(), pool(perSkill, true), pool(perSkill, false)));
        }
        return new CatSimulationResponse(purpose, itemsPerSkill, count, seed, properties.getPriorMean(),
                properties.getPriorSd(), bankSizes, synthetic, results);
    }

    /** Mean over skills (each with the same number of learners); P95 selection time is the worst skill's. */
    private static CatSimulation.Metrics pool(List<CatSimulation.Result> results, boolean staircase) {
        List<CatSimulation.Metrics> metrics = results.stream().map(r -> staircase ? r.staircase() : r.bayes()).toList();
        double n = metrics.size();
        return new CatSimulation.Metrics(
                round(metrics.stream().mapToDouble(CatSimulation.Metrics::mae).sum() / n),
                round(Math.sqrt(metrics.stream().mapToDouble(m -> m.rmse() * m.rmse()).sum() / n)),
                round(metrics.stream().mapToDouble(CatSimulation.Metrics::cefrExactPct).sum() / n),
                round(metrics.stream().mapToDouble(CatSimulation.Metrics::cefrWithinOnePct).sum() / n),
                staircase ? null : round(metrics.stream().mapToDouble(m -> m.coverage90Pct() == null ? 0 : m.coverage90Pct()).sum() / n),
                staircase ? null : round(metrics.stream().mapToDouble(m -> m.averageSd() == null ? 0 : m.averageSd()).sum() / n),
                metrics.stream().mapToDouble(CatSimulation.Metrics::p95SelectionMs).max().orElse(0));
    }

    /** Evenly spread questions at every level, slightly apart around the level's anchor. */
    static List<CatSimulation.Item> syntheticBank(List<Double> anchors) {
        List<CatSimulation.Item> bank = new ArrayList<>();
        for (int level = 0; level < anchors.size(); level++) {
            for (int i = 0; i < SYNTHETIC_PER_LEVEL; i++) {
                bank.add(new CatSimulation.Item(anchors.get(level) - 60 + i * (120.0 / (SYNTHETIC_PER_LEVEL - 1)), level));
            }
        }
        return bank;
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
