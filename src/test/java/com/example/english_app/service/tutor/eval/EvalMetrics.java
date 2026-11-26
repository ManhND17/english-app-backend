package com.example.english_app.service.tutor.eval;

import com.example.english_app.service.tutor.eval.EvalCase.Gold;
import com.example.english_app.service.tutor.eval.EvalResult.CitationRef;
import com.example.english_app.service.tutor.eval.EvalResult.SourceRef;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The numbers of V2 §6.2 that need no human: retrieval rank, citations, latency. */
final class EvalMetrics {

    private EvalMetrics() {
    }

    /** Share of the gold sources found among the first {@code k} sources. */
    static double recallAt(int k, List<Gold> gold, List<SourceRef> sources) {
        if (gold.isEmpty()) {
            return Double.NaN;
        }
        List<SourceRef> top = sources.subList(0, Math.min(k, sources.size()));
        long found = gold.stream().filter(item -> top.stream().anyMatch(source -> item.matches(source.type(),
                source.key()))).count();
        return (double) found / gold.size();
    }

    /** 1 over the rank of the first gold source; 0 when none was found. */
    static double reciprocalRank(List<Gold> gold, List<SourceRef> sources) {
        if (gold.isEmpty()) {
            return Double.NaN;
        }
        for (SourceRef source : sources) {
            if (source.isGold(gold)) {
                return 1.0 / source.n();
            }
        }
        return 0;
    }

    /** Citations that point at a gold source, and all of them. */
    static int[] citationCounts(List<Gold> gold, List<CitationRef> citations) {
        int correct = (int) citations.stream()
                .filter(citation -> gold.stream().anyMatch(item -> item.matches(citation.type(), citation.key())))
                .count();
        return new int[] {correct, citations.size()};
    }

    /** Nearest-rank percentile; NaN for no values. */
    static double percentile(List<Long> values, double percent) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int rank = (int) Math.ceil(percent / 100.0 * sorted.size());
        return sorted.get(Math.max(1, rank) - 1);
    }

    static double mean(List<Double> values) {
        return values.stream().filter(value -> !Double.isNaN(value)).mapToDouble(Double::doubleValue).average()
                .orElse(Double.NaN);
    }

    static String percent(double fraction) {
        return Double.isNaN(fraction) ? "–" : String.format(Locale.ROOT, "%.1f%%", fraction * 100);
    }

    static String decimal(double value) {
        return Double.isNaN(value) ? "–" : String.format(Locale.ROOT, "%.3f", value);
    }

    static String millis(double value) {
        return Double.isNaN(value) ? "–" : String.format(Locale.ROOT, "%.0f ms", value);
    }
}
