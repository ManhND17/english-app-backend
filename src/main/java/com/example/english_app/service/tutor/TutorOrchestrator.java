package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.enums.TutorMessageMode;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorConversation;
import com.example.english_app.entity.tutor.TutorDocument;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.repository.tutor.TutorConversationRepository;
import com.example.english_app.repository.tutor.TutorDocumentRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import com.example.english_app.service.tutor.TutorAnswerVerifier.VerifiedAnswer;
import com.example.english_app.service.tutor.TutorLlmClient.Result;
import com.example.english_app.service.tutor.TutorMessageWriter.Usage;
import com.example.english_app.service.tutor.TutorPromptBuilder.AskContext;
import com.example.english_app.service.tutor.port.ExercisePort;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/** Writes one answer on a virtual thread and streams it to the asker (design §4.2, steps 6–11). */
@Slf4j
@Service
public class TutorOrchestrator {

    /** Everything an answer needs; the request thread has already checked ownership, limits and document state. */
    /** @param resultItem the result-screen item the question is about; null for a question asked in the chat */
    public record Job(TutorUser user, long conversationId, long userMessageId, long assistantMessageId,
            TutorMessageMode mode, String question, Long documentId, ExercisePort.ResultItem resultItem,
            long receivedNanos, TutorGuard.Slot slot) {

        TutorEvents.Target target() {
            return new TutorEvents.Target(user.id(), conversationId, assistantMessageId);
        }
    }

    private final KnowledgeRetriever retriever;
    private final LearnerSnapshotService snapshots;
    private final TutorPromptBuilder prompts;
    private final TutorLlmClient llm;
    private final TutorAnswerVerifier verifier;
    private final TutorMessageWriter writer;
    private final TutorEvents events;
    private final TutorGuard guard;
    private final DocumentSummarizer summarizer;
    private final ConversationSummarizer conversationSummarizer;
    private final TutorConversationRepository conversations;
    private final TutorMessageRepository messages;
    private final TutorDocumentRepository documents;
    private final TutorProperties properties;
    private final ObjectMapper objectMapper;
    private final ExercisePort exercises;
    private final TutorMetrics metrics;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public TutorOrchestrator(KnowledgeRetriever retriever, LearnerSnapshotService snapshots,
            TutorPromptBuilder prompts, TutorLlmClient llm, TutorAnswerVerifier verifier, TutorMessageWriter writer,
            TutorEvents events, TutorGuard guard, DocumentSummarizer summarizer,
            ConversationSummarizer conversationSummarizer, TutorConversationRepository conversations,
            TutorMessageRepository messages, TutorDocumentRepository documents, TutorProperties properties,
            ObjectMapper objectMapper, ExercisePort exercises, TutorMetrics metrics) {
        this.retriever = retriever;
        this.snapshots = snapshots;
        this.prompts = prompts;
        this.llm = llm;
        this.verifier = verifier;
        this.writer = writer;
        this.events = events;
        this.guard = guard;
        this.summarizer = summarizer;
        this.conversationSummarizer = conversationSummarizer;
        this.conversations = conversations;
        this.messages = messages;
        this.documents = documents;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.exercises = exercises;
        this.metrics = metrics;
    }

    public void start(Job job) {
        try {
            executor.execute(() -> run(job));
        } catch (RuntimeException e) {
            guard.release(job.slot());
            throw e;
        }
    }

    void run(Job job) {
        AnswerStream stream = new AnswerStream(job.target(), job.receivedNanos(), events,
                writer, guard::cancelRequested, properties.getDeltaFlushInterval(), properties.getDeltaFlushChars(),
                properties.getContentSaveInterval());
        try {
            if (job.mode() == TutorMessageMode.SUMMARY) {
                summarize(job, stream);
            } else {
                answer(job, stream);
            }
        } catch (AppException e) {
            fail(job, stream, e.getErrorCode(), e);
        } catch (TutorAiException e) {
            fail(job, stream, ErrorCode.TUTOR_AI_UNAVAILABLE, e);
        } catch (RuntimeException e) {
            log.error("Tutor answer crashed: messageId={}", job.assistantMessageId(), e);
            fail(job, stream, ErrorCode.TUTOR_AI_UNAVAILABLE, e);
        } finally {
            guard.release(job.slot());
        }
        conversationSummarizer.summarizeIfLong(job.conversationId());
    }

    private void answer(Job job, AnswerStream stream) {
        TutorConversation conversation = conversations.findById(job.conversationId())
                .orElseThrow(ErrorCode.TUTOR_CONVERSATION_NOT_FOUND::toException);
        TutorDocument bound = conversation.getDocumentId() == null ? null
                : documents.findById(conversation.getDocumentId()).orElse(null);
        boolean attachments = documents.findByConversationIdOrderById(conversation.getId()).stream()
                .anyMatch(document -> document.getStatus() == TutorDocumentStatus.READY);
        CompletableFuture<LearnerSnapshot> snapshot = job.user().student()
                ? CompletableFuture.supplyAsync(() -> snapshots.forStudent(job.user().id()), executor)
                : CompletableFuture.completedFuture(null);
        List<TutorMessage> history = history(conversation, job.userMessageId());
        List<RetrievedChunk> sources = retrieve(job, snapshot, bound, attachments ? conversation.getId() : null,
                searchQuery(job, history));
        LearnerSnapshot learner = join(snapshot);
        long preparedMillis = (System.nanoTime() - job.receivedNanos()) / 1_000_000;
        AskContext context = new AskContext(job.user(), learner, bound == null ? null : bound.getTitle(),
                attachments, conversation.getSummary(), history, sources, job.resultItem(),
                unsolvedExercises(job.user(), sources));
        Result result = llm.stream(prompts.ask(context, job.question()), properties.getAnswerTimeout(),
                stream::accept);
        stream.flush();
        log.info("Tutor answer {}: {} sources, prepared in {} ms, first text after {} ms, tokens {}/{}",
                job.assistantMessageId(), sources.size(), preparedMillis, stream.latencyMillis(), result.inputTokens(),
                result.outputTokens());
        metrics.timing(preparedMillis, stream.latencyMillis());
        VerifiedAnswer verified = verifier.verify(result.text(), sources, learner,
                job.resultItem() == null ? null : job.resultItem().exerciseId());
        finish(job, stream, result.stopped() ? TutorMessageStatus.CANCELLED : TutorMessageStatus.COMPLETED,
                verified.content(), verified.citations(), verified.actions(), result.inputTokens(),
                result.outputTokens());
    }

    private void summarize(Job job, AnswerStream stream) {
        DocumentSummarizer.Outcome outcome = summarizer.summarize(job.user(), job.documentId(), stream,
                properties.getSummaryTimeout());
        stream.flush();
        ArrayNode none = objectMapper.createArrayNode();
        finish(job, stream, outcome.stopped() ? TutorMessageStatus.CANCELLED : TutorMessageStatus.COMPLETED,
                outcome.text(), none, none, outcome.inputTokens(), outcome.outputTokens());
    }

    /**
     * What the sources are searched with: a short follow-up is joined to the question before it, and a result-screen
     * question to the item it is about.
     */
    private String searchQuery(Job job, List<TutorMessage> history) {
        String query = job.question();
        if (properties.isQueryRewrite()) {
            String previous = history.stream()
                    .filter(message -> message.getRole() == TutorMessageRole.USER)
                    .reduce((first, second) -> second)
                    .map(TutorMessage::getContent)
                    .orElse(null);
            query = FollowUpQuestions.searchQuery(query, previous);
        }
        ExercisePort.ResultItem item = job.resultItem();
        if (item != null) {
            query = query + "\n" + item.question() + (item.grammarName() == null ? "" : "\n" + item.grammarName());
        }
        return query;
    }

    /**
     * Exercises among the sources that the student has not submitted: their answers are kept from the model, so asking
     * the tutor is not a way round doing them. If the check fails, every one is treated as unsubmitted.
     */
    private Set<Long> unsolvedExercises(TutorUser user, List<RetrievedChunk> sources) {
        if (!user.student()) {
            return Set.of();
        }
        Set<Long> given = sources.stream()
                .filter(chunk -> chunk.sourceType() == KbSourceType.EXERCISE_ITEM)
                .map(RetrievedChunk::refId)
                .collect(Collectors.toSet());
        if (given.isEmpty()) {
            return given;
        }
        try {
            Set<Long> unsolved = new HashSet<>(given);
            unsolved.removeAll(exercises.submittedExercises(user.id(), given));
            return unsolved;
        } catch (RuntimeException e) {
            log.warn("Cannot read submitted exercises, hiding every answer: studentId={}", user.id(), e);
            return given;
        }
    }

    private List<RetrievedChunk> retrieve(Job job, CompletableFuture<LearnerSnapshot> snapshot, TutorDocument bound,
            Long conversationWithAttachments, String searchQuery) {
        Long documentId = bound != null && bound.getStatus() == TutorDocumentStatus.READY ? bound.getId() : null;
        try {
            LearnerSnapshot learner = join(snapshot);
            return retriever.retrieve(job.user(), learner == null ? null : learner.cefr(), searchQuery, documentId,
                    conversationWithAttachments);
        } catch (RuntimeException e) {
            // Answer without sources rather than not at all; the prompt then says nothing was found.
            log.warn("Tutor retrieval failed: messageId={}", job.assistantMessageId(), e);
            return List.of();
        }
    }

    private LearnerSnapshot join(CompletableFuture<LearnerSnapshot> snapshot) {
        try {
            return snapshot.join();
        } catch (RuntimeException e) {
            log.warn("Learner snapshot failed", e);
            return null;
        }
    }

    /** The latest turns before the question, skipping the part already folded into the conversation summary. */
    private List<TutorMessage> history(TutorConversation conversation, long questionId) {
        int limit = properties.getHistoryTurns() * 2;
        if (limit == 0) {
            return List.of();
        }
        long after = conversation.getSummarizedUntilId() == null ? 0 : conversation.getSummarizedUntilId();
        List<TutorMessage> recent = new ArrayList<>(messages.findByConversationIdAndIdLessThanOrderByIdDesc(
                conversation.getId(), questionId, PageRequest.of(0, limit)));
        return recent.stream()
                .filter(message -> message.getId() > after)
                .filter(message -> message.getRole() == TutorMessageRole.USER
                        || message.getStatus() == TutorMessageStatus.COMPLETED
                        || message.getStatus() == TutorMessageStatus.CANCELLED)
                .filter(message -> !message.getContent().isBlank())
                .sorted(Comparator.comparing(TutorMessage::getId))
                .toList();
    }

    private void finish(Job job, AnswerStream stream, TutorMessageStatus status, String content, ArrayNode citations,
            ArrayNode actions, Integer inputTokens, Integer outputTokens) {
        Usage usage = new Usage(inputTokens, outputTokens, stream.latencyMillis(), properties.answerModel());
        if (!writer.finish(job.assistantMessageId(), status, content, citations, actions, usage)) {
            return;
        }
        if (!citations.isEmpty()) {
            events.citations(job.target(), citations);
        }
        if (!actions.isEmpty()) {
            events.actions(job.target(), actions);
        }
        events.done(job.target(), status, content, citations, actions, inputTokens, outputTokens);
        metrics.answered(job.mode(), status, null);
    }

    private void fail(Job job, AnswerStream stream, ErrorCode code, Exception cause) {
        if (code == ErrorCode.TUTOR_AI_UNAVAILABLE) {
            log.warn("Tutor answer failed: messageId={}, cause={}", job.assistantMessageId(), cause.toString());
        }
        try {
            String written = stream.visible();
            if (writer.finish(job.assistantMessageId(), TutorMessageStatus.FAILED, written, null, null,
                    new Usage(null, null, stream.latencyMillis(), properties.answerModel()))) {
                events.error(job.target(), code, written);
                metrics.answered(job.mode(), TutorMessageStatus.FAILED, code);
                if (code == ErrorCode.TUTOR_AI_UNAVAILABLE) {
                    guard.refundQuestion(job.user().id());
                }
            }
        } catch (RuntimeException e) {
            log.error("Cannot record failed tutor answer: messageId={}", job.assistantMessageId(), e);
        }
    }

    @PreDestroy
    public void close() {
        executor.shutdownNow();
    }
}
