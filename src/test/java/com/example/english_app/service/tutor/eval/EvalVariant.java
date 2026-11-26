package com.example.english_app.service.tutor.eval;

import com.example.english_app.service.tutor.KnowledgeRetriever.RetrievalOptions;

/**
 * The configurations compared (V2 §6.1). Each adds one part to the one before, so the difference between two
 * neighbours is that part's contribution. The model, questions and output budget are the same for all.
 */
public enum EvalVariant {

    /** The model alone: no sources, no learner data. */
    M1(false, new RetrievalOptions(false, false, false, false), false, false),
    /** Sources by meaning only. */
    M2(true, new RetrievalOptions(true, false, false, false), false, false),
    /** Meaning and keywords, merged by reciprocal rank. */
    M3(true, new RetrievalOptions(true, true, false, false), false, false),
    /** Plus the learner's level (CEFR boost) and their learning data. */
    M4(true, new RetrievalOptions(true, true, true, false), true, false),
    /** Plus related grammar points: what runs in production. */
    M5(true, RetrievalOptions.ALL, true, false),
    /** Plus a short follow-up searched together with the question before it. */
    M6(true, RetrievalOptions.ALL, true, true);

    private final boolean retrieval;
    private final RetrievalOptions options;
    private final boolean snapshot;
    private final boolean rewrite;

    EvalVariant(boolean retrieval, RetrievalOptions options, boolean snapshot, boolean rewrite) {
        this.retrieval = retrieval;
        this.options = options;
        this.snapshot = snapshot;
        this.rewrite = rewrite;
    }

    public boolean retrieval() {
        return retrieval;
    }

    public RetrievalOptions options() {
        return options;
    }

    /** Whether the prompt carries the student's learning data; a question about it is not asked without. */
    public boolean snapshot() {
        return snapshot;
    }

    public boolean rewrite() {
        return rewrite;
    }
}
