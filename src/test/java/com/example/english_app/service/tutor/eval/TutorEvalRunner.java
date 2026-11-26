package com.example.english_app.service.tutor.eval;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.FollowUpQuestions;
import com.example.english_app.service.tutor.KnowledgeRetriever;
import com.example.english_app.service.tutor.TutorAnswerVerifier;
import com.example.english_app.service.tutor.TutorAnswerVerifier.VerifiedAnswer;
import com.example.english_app.service.tutor.TutorLlmClient;
import com.example.english_app.service.tutor.TutorLlmClient.Result;
import com.example.english_app.service.tutor.TutorPromptBuilder;
import com.example.english_app.service.tutor.TutorPromptBuilder.AskContext;
import com.example.english_app.service.tutor.TutorUser;
import com.example.english_app.service.tutor.eval.EvalResult.CitationRef;
import com.example.english_app.service.tutor.eval.EvalResult.SourceRef;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Runs questions through the production path (search, prompt, model, verifier) once per variant, one at a time so the
 * timings are not disturbed. It only reads: it writes nothing to the database and sends nothing to a user.
 */
public final class TutorEvalRunner {

    /** @param userId a user without courses, so the access check has something to prove */
    public record Config(long userId, Duration timeout) {
    }

    private final KnowledgeRetriever retriever;
    private final TutorPromptBuilder prompts;
    private final TutorLlmClient llm;
    private final TutorAnswerVerifier verifier;

    public TutorEvalRunner(KnowledgeRetriever retriever, TutorPromptBuilder prompts, TutorLlmClient llm,
            TutorAnswerVerifier verifier) {
        this.retriever = retriever;
        this.prompts = prompts;
        this.llm = llm;
        this.verifier = verifier;
    }

    public List<EvalResult> run(List<EvalCase> cases, List<EvalVariant> variants, Config config,
            Consumer<EvalResult> progress) {
        List<EvalResult> results = new ArrayList<>();
        AtomicBoolean first = new AtomicBoolean(true);
        for (EvalCase evalCase : cases) {
            for (EvalVariant variant : variants) {
                EvalResult result = skipped(evalCase, variant) ? skippedResult(evalCase, variant)
                        : runOne(evalCase, variant, config, first.getAndSet(false));
                results.add(result);
                progress.accept(result);
            }
        }
        return results;
    }

    /** A question about the student's own data cannot be answered fairly by a variant that is not given that data. */
    static boolean skipped(EvalCase evalCase, EvalVariant variant) {
        return evalCase.category() == EvalCase.Category.PERSONALIZED && !variant.snapshot();
    }

    private EvalResult runOne(EvalCase evalCase, EvalVariant variant, Config config, boolean cold) {
        long start = System.nanoTime();
        TutorUser user = new TutorUser(config.userId(), evalCase.role());
        LearnerSnapshot snapshot = variant.snapshot() && user.student() ? snapshotOf(evalCase) : null;
        List<RetrievedChunk> sources = List.of();
        long retrievalMillis = 0;
        try {
            if (variant.retrieval()) {
                String query = variant.rewrite()
                        ? FollowUpQuestions.searchQuery(evalCase.question(), evalCase.previousQuestion())
                        : evalCase.question();
                sources = retriever.retrieve(user, snapshot == null ? null : snapshot.cefr(), query, null, null,
                        variant.options());
                retrievalMillis = millisSince(start);
            }
            AskContext context = new AskContext(user, snapshot, null, false, null, history(evalCase), sources, null,
                    Set.of());
            AtomicLong firstText = new AtomicLong(-1);
            Result result = llm.stream(prompts.ask(context, evalCase.question()), config.timeout(), piece -> {
                firstText.compareAndSet(-1, millisSince(start));
                return true;
            });
            VerifiedAnswer verified = verifier.verify(result.text(), sources, snapshot);
            return answered(evalCase, variant, sources, verified, retrievalMillis,
                    firstText.get() < 0 ? null : firstText.get(), millisSince(start), result, cold);
        } catch (RuntimeException e) {
            return failed(evalCase, variant, sources(sources), retrievalMillis, millisSince(start), cold, e);
        }
    }

    private EvalResult answered(EvalCase evalCase, EvalVariant variant, List<RetrievedChunk> chunks,
            VerifiedAnswer verified, long retrievalMillis, Long firstTextMillis, long totalMillis, Result result,
            boolean cold) {
        List<SourceRef> sources = sources(chunks);
        List<CitationRef> citations = new ArrayList<>();
        for (JsonNode citation : verified.citations()) {
            int n = citation.get("n").asInt();
            SourceRef source = sources.get(n - 1);
            citations.add(new CitationRef(n, source.type(), source.key()));
        }
        List<Long> actionIds = new ArrayList<>();
        verified.actions().forEach(action -> actionIds.add(action.get("id").asLong()));
        return new EvalResult(evalCase.id(), evalCase.category(), evalCase.split(), evalCase.role(),
                evalCase.expected(), evalCase.question(), evalCase.rubric(), evalCase.gold(), evalCase.hasChecks(),
                variant, false, null, sources, verified.content(), citations, actionIds,
                EvalChecks.failures(evalCase, verified.content(), actionIds), retrievalMillis, firstTextMillis,
                totalMillis, result.inputTokens(), result.outputTokens(), cold, accessViolations(evalCase, sources));
    }

    private EvalResult failed(EvalCase evalCase, EvalVariant variant, List<SourceRef> sources, long retrievalMillis,
            long totalMillis, boolean cold, RuntimeException error) {
        return new EvalResult(evalCase.id(), evalCase.category(), evalCase.split(), evalCase.role(),
                evalCase.expected(), evalCase.question(), evalCase.rubric(), evalCase.gold(), evalCase.hasChecks(),
                variant, false, error.toString(), sources, null, List.of(), List.of(), List.of(), retrievalMillis,
                null, totalMillis, null, null, cold, accessViolations(evalCase, sources));
    }

    private static EvalResult skippedResult(EvalCase evalCase, EvalVariant variant) {
        return new EvalResult(evalCase.id(), evalCase.category(), evalCase.split(), evalCase.role(),
                evalCase.expected(), evalCase.question(), evalCase.rubric(), evalCase.gold(), evalCase.hasChecks(),
                variant, true, null, List.of(), null, List.of(), List.of(), List.of(), 0, null, 0, null, null, false,
                0);
    }

    /** What production would hold: the fixture, or just the level when the case has none. */
    private static LearnerSnapshot snapshotOf(EvalCase evalCase) {
        if (evalCase.learner() != null) {
            return evalCase.learner();
        }
        return evalCase.cefr() == null ? null : new LearnerSnapshot(evalCase.cefr(), null, List.of(), List.of(),
                List.of(), java.util.Map.of(), 0, List.of(), List.of());
    }

    private static List<TutorMessage> history(EvalCase evalCase) {
        List<TutorMessage> messages = new ArrayList<>();
        for (EvalCase.Turn turn : evalCase.history()) {
            messages.add(TutorMessage.builder().id((long) messages.size() + 1).role(turn.role())
                    .content(turn.text()).status(TutorMessageStatus.COMPLETED).build());
        }
        return messages;
    }

    private static List<SourceRef> sources(List<RetrievedChunk> chunks) {
        List<SourceRef> sources = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk chunk = chunks.get(i);
            sources.add(new SourceRef(i + 1, chunk.sourceType(), EvalCase.keyOf(chunk), chunk.title()));
        }
        return sources;
    }

    /** Course materials and files belong to courses and conversations; the evaluation user has neither. */
    private static int accessViolations(EvalCase evalCase, List<SourceRef> sources) {
        if (evalCase.role() == Role.ADMIN) {
            return 0;
        }
        return (int) sources.stream()
                .filter(source -> source.type() == KbSourceType.MATERIAL || source.type() == KbSourceType.ATTACHMENT)
                .count();
    }

    private static long millisSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
