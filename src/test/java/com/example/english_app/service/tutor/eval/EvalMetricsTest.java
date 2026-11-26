package com.example.english_app.service.tutor.eval;

import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.service.tutor.eval.EvalCase.Gold;
import com.example.english_app.service.tutor.eval.EvalResult.CitationRef;
import com.example.english_app.service.tutor.eval.EvalResult.SourceRef;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EvalMetricsTest {

    private static final Gold PERFECT = new Gold(KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT");
    private static final Gold PAST = new Gold(KbSourceType.GRAMMAR_POINT, "PAST_SIMPLE");

    private final List<SourceRef> sources = List.of(
            new SourceRef(1, KbSourceType.GRAMMAR_POINT, "ARTICLES", "Articles"),
            new SourceRef(2, KbSourceType.GRAMMAR_POINT, "present_perfect", "Present perfect"),
            new SourceRef(3, KbSourceType.VOCABULARY, "since", "since"));

    @Test
    void recallCountsTheGoldSourcesInsideTheFirstK() {
        assertThat(EvalMetrics.recallAt(5, List.of(PERFECT), sources)).isEqualTo(1.0);
        assertThat(EvalMetrics.recallAt(1, List.of(PERFECT), sources)).isZero();
        assertThat(EvalMetrics.recallAt(5, List.of(PERFECT, PAST), sources)).isEqualTo(0.5);
        assertThat(EvalMetrics.recallAt(5, List.of(), sources)).isNaN();
    }

    @Test
    void theKeyIsComparedWithoutCaseAndTheTypeMustMatch() {
        Gold vocabularyNamedLikeAGrammarCode = new Gold(KbSourceType.VOCABULARY, "PRESENT_PERFECT");

        assertThat(EvalMetrics.recallAt(5, List.of(vocabularyNamedLikeAGrammarCode), sources)).isZero();
    }

    @Test
    void reciprocalRankIsOneOverTheRankOfTheFirstGoldSource() {
        assertThat(EvalMetrics.reciprocalRank(List.of(PERFECT), sources)).isEqualTo(0.5);
        assertThat(EvalMetrics.reciprocalRank(List.of(PAST), sources)).isZero();
        assertThat(EvalMetrics.reciprocalRank(List.of(), sources)).isNaN();
    }

    @Test
    void citationsAreCountedAgainstTheGoldSources() {
        List<CitationRef> citations = List.of(new CitationRef(2, KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT"),
                new CitationRef(1, KbSourceType.GRAMMAR_POINT, "ARTICLES"));

        assertThat(EvalMetrics.citationCounts(List.of(PERFECT), citations)).containsExactly(1, 2);
    }

    @Test
    void percentilesUseTheNearestRank() {
        List<Long> values = List.of(900L, 100L, 300L, 200L, 500L, 400L, 800L, 700L, 600L, 1000L);

        assertThat(EvalMetrics.percentile(values, 50)).isEqualTo(500);
        assertThat(EvalMetrics.percentile(values, 95)).isEqualTo(1000);
        assertThat(EvalMetrics.percentile(List.of(), 50)).isNaN();
        assertThat(EvalMetrics.percentile(List.of(7L), 95)).isEqualTo(7);
    }

    @Test
    void theMeanLeavesOutQuestionsWithNothingToMeasure() {
        assertThat(EvalMetrics.mean(List.of(1.0, Double.NaN, 0.5))).isCloseTo(0.75, within(1e-9));
        assertThat(EvalMetrics.mean(List.of(Double.NaN))).isNaN();
    }

    @Test
    void numbersAreWrittenTheSameInEveryLocale() {
        assertThat(EvalMetrics.percent(0.8125)).isEqualTo("81.3%");
        assertThat(EvalMetrics.decimal(0.5)).isEqualTo("0.500");
        assertThat(EvalMetrics.percent(Double.NaN)).isEqualTo("–");
    }
}
