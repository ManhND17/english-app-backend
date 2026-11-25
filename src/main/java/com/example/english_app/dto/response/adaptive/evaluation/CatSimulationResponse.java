package com.example.english_app.dto.response.adaptive.evaluation;

import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.service.assessment.cat.CatSimulation;

import java.util.List;
import java.util.Map;

/**
 * Simulated placement or final test: learners with a known true ability, same bank and number of questions, staircase
 * against the Bayesian model, per scenario (pure 1PL, guessing, mislabelled difficulty). Metrics are the mean over
 * vocabulary, grammar, reading and listening. A simulation is not evidence of real learning outcomes.
 *
 * @param bankSizes      placement-ready questions per skill in the real bank
 * @param syntheticBanks skills whose real bank is too small, simulated on an evenly spread synthetic bank instead
 */
public record CatSimulationResponse(TestPurpose purpose, int itemsPerSkill, int learners, long seed, double priorMean,
                                    double priorSd, Map<String, Integer> bankSizes, List<String> syntheticBanks,
                                    List<ScenarioResult> scenarios) {

    public record ScenarioResult(String key, String label, double guessing, double difficultyNoise,
                                 CatSimulation.Metrics staircase, CatSimulation.Metrics bayes) {
    }
}
