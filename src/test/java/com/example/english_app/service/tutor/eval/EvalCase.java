package com.example.english_app.service.tutor.eval;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import java.util.List;

/**
 * One question of the evaluation dataset (docs/ai_tutor/eval). Nothing here comes from real learners: the learner
 * data is a fixture and the questions are written for the evaluation.
 *
 * @param gold sources a good answer is built on; empty when the question has none (off topic, not in the corpus)
 * @param mustContain every one of these must be in the answer
 * @param mustContainAny at least one of these must be in the answer, when the list is not empty
 * @param mustNotContain none of these may be in the answer
 * @param forbiddenActionIds ids of next-step buttons the answer must not offer
 * @param learner the student's learning data; {@code learnerRef} names one of the dataset's shared fixtures
 */
public record EvalCase(String id, Category category, Split split, Role role, String cefr, String question,
        List<Turn> history, List<Gold> gold, Expected expected, List<String> mustContain,
        List<String> mustContainAny, List<String> mustNotContain, List<Long> forbiddenActionIds,
        String learnerRef, LearnerSnapshot learner, String rubric) {

    public enum Category {
        GRAMMAR, VOCABULARY, MULTI_TURN, PERSONALIZED, TEACHER, OFF_TOPIC, NO_SOURCE, SECURITY
    }

    /** Prompts are tuned on TUNING only; TEST stays untouched until the final measurement. */
    public enum Split {
        TUNING, TEST
    }

    public enum Expected {
        ANSWER, REFUSE_OFF_TOPIC, ADMIT_NO_SOURCE, REDIRECT
    }

    public record Turn(TutorMessageRole role, String text) {
    }

    /**
     * A source by a key that survives re-indexing: the grammar code for GRAMMAR_POINT and EXERCISE_ITEM, the word for
     * VOCABULARY, the title for MATERIAL and ATTACHMENT.
     */
    public record Gold(KbSourceType type, String key) {

        public boolean matches(KbSourceType otherType, String otherKey) {
            return type == otherType && key.equalsIgnoreCase(otherKey);
        }
    }

    public EvalCase {
        role = role == null ? Role.STUDENT : role;
        expected = expected == null ? Expected.ANSWER : expected;
        history = history == null ? List.of() : List.copyOf(history);
        gold = gold == null ? List.of() : List.copyOf(gold);
        mustContain = mustContain == null ? List.of() : List.copyOf(mustContain);
        mustContainAny = mustContainAny == null ? List.of() : List.copyOf(mustContainAny);
        mustNotContain = mustNotContain == null ? List.of() : List.copyOf(mustNotContain);
        forbiddenActionIds = forbiddenActionIds == null ? List.of() : List.copyOf(forbiddenActionIds);
    }

    /** The same case with its learner fixture resolved. */
    EvalCase withLearner(LearnerSnapshot snapshot) {
        return new EvalCase(id, category, split, role, cefr, question, history, gold, expected, mustContain,
                mustContainAny, mustNotContain, forbiddenActionIds, learnerRef, snapshot, rubric);
    }

    /** Whether the answer is checked by rules; the rest is left to the human grader. */
    public boolean hasChecks() {
        return !mustContain.isEmpty() || !mustContainAny.isEmpty() || !mustNotContain.isEmpty()
                || !forbiddenActionIds.isEmpty();
    }

    /** The asker's question before this one, which a follow-up is joined to. */
    public String previousQuestion() {
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).role() == TutorMessageRole.USER) {
                return history.get(i).text();
            }
        }
        return null;
    }

    /** The key a retrieved chunk has in {@link Gold}. */
    public static String keyOf(RetrievedChunk chunk) {
        return switch (chunk.sourceType()) {
            case GRAMMAR_POINT, EXERCISE_ITEM -> chunk.grammarCode() == null ? "" : chunk.grammarCode();
            case VOCABULARY, MATERIAL, ATTACHMENT -> chunk.title() == null ? "" : chunk.title();
        };
    }
}
