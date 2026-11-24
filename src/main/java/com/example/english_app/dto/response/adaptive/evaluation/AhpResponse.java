package com.example.english_app.dto.response.adaptive.evaluation;

import java.util.List;
import java.util.Map;

/**
 * Weights of the four criteria (summing to 1), their consistency, and the priority weights of the daily plan: each
 * criterion's weight divided by the weight of NEED. {@code configuration} lists the environment variables to set.
 */
public record AhpResponse(List<String> criteria, int judges, Map<String, Double> weights, double lambdaMax,
                          double consistencyIndex, double consistencyRatio, boolean consistent,
                          List<Double> judgeConsistencyRatios, Map<String, Double> priorityWeights,
                          Map<String, String> configuration) {
}
