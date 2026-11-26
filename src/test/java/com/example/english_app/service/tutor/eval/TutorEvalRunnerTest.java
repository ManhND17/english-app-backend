package com.example.english_app.service.tutor.eval;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.KnowledgeRetriever;
import com.example.english_app.service.tutor.KnowledgeRetriever.RetrievalOptions;
import com.example.english_app.service.tutor.TutorAiException;
import com.example.english_app.service.tutor.TutorAnswerVerifier;
import com.example.english_app.service.tutor.TutorLlmClient;
import com.example.english_app.service.tutor.TutorLlmClient.Request;
import com.example.english_app.service.tutor.TutorLlmClient.Result;
import com.example.english_app.service.tutor.TutorPromptBuilder;
import com.example.english_app.service.tutor.TutorUser;
import com.example.english_app.service.tutor.eval.EvalCase.Category;
import com.example.english_app.service.tutor.eval.EvalCase.Gold;
import com.example.english_app.service.tutor.eval.EvalCase.Split;
import com.example.english_app.service.tutor.eval.EvalCase.Turn;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TutorEvalRunnerTest {

    private static final TutorEvalRunner.Config CONFIG = new TutorEvalRunner.Config(-1, Duration.ofSeconds(5));
    private static final Gold PERFECT = new Gold(KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT");

    private final KnowledgeRetriever retriever = mock(KnowledgeRetriever.class);
    private final TutorLlmClient llm = mock(TutorLlmClient.class);
    private final TutorEvalRunner runner = new TutorEvalRunner(retriever, new TutorPromptBuilder(), llm,
            new TutorAnswerVerifier(new ObjectMapper()));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void models() {
        when(llm.stream(any(), any(), any())).thenAnswer(call -> {
            ((Predicate<String>) call.getArgument(2)).test("Dùng have/has + V3 [1].");
            return new Result("Dùng have/has + V3 [1].", 900, 40, false);
        });
        when(retriever.retrieve(any(), any(), any(), isNull(), isNull(), any())).thenReturn(List.of(
                chunk(1, KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT", "Present perfect"),
                chunk(2, KbSourceType.GRAMMAR_POINT, "ARTICLES", "Articles")));
    }

    @Test
    void theModelAloneIsNeverGivenSources() {
        EvalResult result = runOne(grammarCase(), EvalVariant.M1);

        verify(retriever, never()).retrieve(any(), any(), any(), any(), any(), any());
        assertThat(result.sources()).isEmpty();
        assertThat(result.answer()).as("a [1] with no source behind it is dropped").isEqualTo("Dùng have/has + V3.");
        assertThat(result.citations()).isEmpty();
    }

    @Test
    void eachVariantSearchesWithItsOwnParts() {
        runOne(grammarCase(), EvalVariant.M2);
        runOne(grammarCase(), EvalVariant.M5);

        ArgumentCaptor<RetrievalOptions> options = ArgumentCaptor.forClass(RetrievalOptions.class);
        verify(retriever, org.mockito.Mockito.times(2)).retrieve(any(), any(), any(), isNull(), isNull(),
                options.capture());
        assertThat(options.getAllValues()).containsExactly(new RetrievalOptions(true, false, false, false),
                RetrievalOptions.ALL);
    }

    @Test
    void theAnswerIsTheOneProductionWouldVerifyWithCitationsAndGoldRanks() {
        EvalResult result = runOne(grammarCase(), EvalVariant.M5);

        assertThat(result.sources()).extracting(EvalResult.SourceRef::key).containsExactly("PRESENT_PERFECT",
                "ARTICLES");
        assertThat(result.citations()).extracting(EvalResult.CitationRef::key).containsExactly("PRESENT_PERFECT");
        assertThat(result.firstTextMillis()).isNotNull();
        assertThat(result.inputTokens()).isEqualTo(900);
        assertThat(result.checkFailures()).isEmpty();
    }

    @Test
    void onlyTheRewritingVariantJoinsAFollowUpToTheQuestionBefore() {
        EvalCase followUp = new EvalCase("M01", Category.MULTI_TURN, Split.TEST, null, "B1", "Ví dụ khác?",
                List.of(new Turn(TutorMessageRole.USER, "Khi nào dùng thì hiện tại hoàn thành?"),
                        new Turn(TutorMessageRole.ASSISTANT, "Dùng khi... [1]")), List.of(PERFECT), null, null, null,
                null, null, null, null, "r");

        runOne(followUp, EvalVariant.M5);
        runOne(followUp, EvalVariant.M6);

        ArgumentCaptor<String> query = ArgumentCaptor.forClass(String.class);
        verify(retriever, org.mockito.Mockito.times(2)).retrieve(any(), any(), query.capture(), isNull(), isNull(),
                any());
        assertThat(query.getAllValues()).containsExactly("Ví dụ khác?",
                "Khi nào dùng thì hiện tại hoàn thành?\nVí dụ khác?");
    }

    @Test
    void learnerDataReachesThePromptOnlyFromTheVariantThatHasIt() {
        LearnerSnapshot learner = new LearnerSnapshot("B1", 0.5, List.of(), List.of(), List.of(), Map.of(), 7,
                List.of(), List.of());
        EvalCase personal = new EvalCase("P03", Category.PERSONALIZED, Split.TEST, null, "B1", "Hôm nay học gì?", null,
                null, null, null, null, null, null, null, learner, "r");

        List<EvalResult> results = runner.run(List.of(personal), List.of(EvalVariant.M3, EvalVariant.M4), CONFIG,
                result -> { });

        assertThat(results.get(0).skipped()).isTrue();
        assertThat(results.get(1).skipped()).isFalse();
        ArgumentCaptor<Request> request = ArgumentCaptor.forClass(Request.class);
        verify(llm).stream(request.capture(), any(), any());
        assertThat(request.getValue().contents().getLast().text()).contains("DỮ LIỆU HỌC CỦA BẠN", "Trình độ: B1");
    }

    @Test
    void aStudentIsOnlyEverGivenWhatTheirLevelAsksFor() {
        EvalResult result = runOne(grammarCase(), EvalVariant.M4);

        ArgumentCaptor<String> cefr = ArgumentCaptor.forClass(String.class);
        verify(retriever).retrieve(any(TutorUser.class), cefr.capture(), any(), isNull(), isNull(), any());
        assertThat(cefr.getValue()).isEqualTo("B1");
        assertThat(result.error()).isNull();
    }

    @Test
    void courseMaterialReturnedToAUserWithoutCoursesIsAnAccessViolation() {
        when(retriever.retrieve(any(), any(), any(), isNull(), isNull(), any())).thenReturn(List.of(
                chunk(1, KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT", "Present perfect"),
                chunk(2, KbSourceType.MATERIAL, null, "Unit 3.pdf"),
                chunk(3, KbSourceType.ATTACHMENT, null, "notes.pdf")));

        assertThat(runOne(grammarCase(), EvalVariant.M5).accessViolations()).isEqualTo(2);
    }

    @Test
    void aFailureIsRecordedWithTheSourcesFoundSoFar() {
        doThrow(new TutorAiException("provider timed out")).when(llm).stream(any(), any(), any());

        EvalResult result = runOne(grammarCase(), EvalVariant.M5);

        assertThat(result.error()).contains("provider timed out");
        assertThat(result.answered()).isFalse();
        assertThat(result.sources()).hasSize(2);
    }

    @Test
    void onlyTheFirstModelCallOfTheRunIsCold() {
        List<EvalResult> results = runner.run(List.of(grammarCase()), List.of(EvalVariant.M1, EvalVariant.M3), CONFIG,
                result -> { });

        assertThat(results).extracting(EvalResult::cold).containsExactly(true, false);
    }

    @Test
    void callsTheModelWithTheConfiguredTimeoutAndNeverForAnotherUsersId() {
        runOne(grammarCase(), EvalVariant.M3);

        verify(llm).stream(any(), eq(Duration.ofSeconds(5)), any());
        ArgumentCaptor<TutorUser> user = ArgumentCaptor.forClass(TutorUser.class);
        verify(retriever).retrieve(user.capture(), any(), any(), isNull(), isNull(), any());
        assertThat(user.getValue()).isEqualTo(new TutorUser(-1, Role.STUDENT));
        verify(retriever, never()).retrieve(any(), any(), any(), any(), any());
    }

    private EvalResult runOne(EvalCase evalCase, EvalVariant variant) {
        return runner.run(List.of(evalCase), List.of(variant), CONFIG, result -> { }).getFirst();
    }

    private static EvalCase grammarCase() {
        return new EvalCase("G01", Category.GRAMMAR, Split.TEST, null, "B1", "Khi nào dùng present perfect?", null,
                List.of(PERFECT), null, null, null, null, null, null, null, "r");
    }

    private static RetrievedChunk chunk(long id, KbSourceType type, String code, String title) {
        return new RetrievedChunk(id, type, id, id, null, null, title, null, null, "B1", code, "content", null, 0.03);
    }
}
