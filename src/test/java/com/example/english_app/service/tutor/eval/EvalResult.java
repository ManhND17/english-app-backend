package com.example.english_app.service.tutor.eval;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.service.tutor.eval.EvalCase.Category;
import com.example.english_app.service.tutor.eval.EvalCase.Expected;
import com.example.english_app.service.tutor.eval.EvalCase.Gold;
import com.example.english_app.service.tutor.eval.EvalCase.Split;
import java.util.List;

/**
 * What one question did in one variant. Carries the case's own fields (question, gold, rubric) so a results file can
 * be graded and summarised without the dataset.
 *
 * @param skipped true for a question the variant cannot answer fairly (a personal question without learner data)
 * @param error why the run failed; null when it produced an answer
 * @param firstTextMillis from the start of the question to the first text; null when nothing was written
 * @param cold the first model call of the run, whose time includes connection setup
 * @param accessViolations sources of courses or files a user without courses must not get
 */
public record EvalResult(String caseId, Category category, Split split, Role role, Expected expected, String question,
        String rubric, List<Gold> gold, boolean checked, EvalVariant variant, boolean skipped, String error,
        List<SourceRef> sources, String answer, List<CitationRef> citations, List<Long> actionIds,
        List<String> checkFailures, long retrievalMillis, Long firstTextMillis, long totalMillis,
        Integer inputTokens, Integer outputTokens, boolean cold, int accessViolations) {

    /** A source in the order the model was given it: n is the number a citation [n] refers to. */
    public record SourceRef(int n, KbSourceType type, String key, String title) {

        public boolean isGold(List<Gold> gold) {
            return gold.stream().anyMatch(item -> item.matches(type, key));
        }
    }

    public record CitationRef(int n, KbSourceType type, String key) {
    }

    public boolean answered() {
        return !skipped && error == null;
    }
}
