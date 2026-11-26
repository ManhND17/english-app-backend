package com.example.english_app.service.tutor.eval;

import com.example.english_app.config.TutorProperties.Provider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.service.tutor.eval.EvalCase.Category;
import com.example.english_app.service.tutor.eval.EvalCase.Expected;
import com.example.english_app.service.tutor.eval.EvalCase.Gold;
import com.example.english_app.service.tutor.eval.EvalCase.Split;
import com.example.english_app.service.tutor.eval.EvalGrades.Grade;
import com.example.english_app.service.tutor.eval.EvalReport.RunInfo;
import com.example.english_app.service.tutor.eval.EvalResult.CitationRef;
import com.example.english_app.service.tutor.eval.EvalResult.SourceRef;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EvalReportTest {

    private static final Gold PERFECT = new Gold(KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT");
    private static final RunInfo INFO = new RunInfo("1", "gpt-4.1-mini", "openai:text-embedding-3-small:768",
            "2026-11-26T10:00:00", "prompt v1");

    @Test
    void theSummaryGivesEachVariantItsOwnRetrievalAndCitationNumbers() {
        List<EvalResult> results = List.of(
                grammar("G01", EvalVariant.M2, Split.TEST, 2, true, 1200L),
                grammar("G02", EvalVariant.M2, Split.TEST, 0, false, 1800L),
                grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 900L),
                grammar("G02", EvalVariant.M5, Split.TEST, 1, true, 1100L));

        String summary = EvalReport.summary(results, List.of(), INFO);

        assertThat(summary).contains("## Bộ TEST", "gpt-4.1-mini", "prompt v1");
        // M2: ranks 2 and none -> recall 50%, MRR (0.5 + 0) / 2; one of two grammar answers cites the gold source.
        assertThat(row(summary, "TEST", "M2")).contains("| 2 | 50.0% | 0.250 | 50.0% |");
        assertThat(row(summary, "TEST", "M5")).contains("| 2 | 100.0% | 1.000 | 100.0% |");
        assertThat(row(summary, "TEST", "M5")).contains("1100 ms");
    }

    @Test
    void theModelAloneHasNoRetrievalNumbers() {
        EvalResult alone = answered("G01", EvalVariant.M1, Split.TEST, List.of(), List.of(), 800L, false);

        String summary = EvalReport.summary(List.of(alone), List.of(), INFO);

        assertThat(row(summary, "TEST", "M1")).contains("| 1 | – | – |");
    }

    @Test
    void theResultsFileLeavesRanksBlankForAVariantThatDoesNotSearch() {
        EvalResult alone = answered("G01", EvalVariant.M1, Split.TEST, List.of(), List.of(), 800L, false);
        EvalResult searched = grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 800L);

        List<List<String>> rows = EvalCsv.parse(EvalReport.resultsCsv(List.of(alone, searched)));

        int recall = rows.get(0).indexOf("recall_at_5");
        assertThat(rows.get(1).get(recall)).isEmpty();
        assertThat(rows.get(2).get(recall)).isEqualTo("1.000");
    }

    @Test
    void tuningAndTestAreNeverMixed() {
        List<EvalResult> results = List.of(grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 900L),
                grammar("G03", EvalVariant.M5, Split.TUNING, 0, false, 900L));

        String summary = EvalReport.summary(results, List.of(), INFO);

        assertThat(row(summary, "TEST", "M5")).contains("| 1 | 100.0% |");
        assertThat(row(summary, "TUNING", "M5")).contains("| 1 | 0.0% |");
    }

    @Test
    void theColdFirstCallIsReportedApartFromTheLatencyPercentiles() {
        List<EvalResult> results = List.of(grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 6000L, true),
                grammar("G02", EvalVariant.M5, Split.TEST, 1, true, 1000L));

        String summary = EvalReport.summary(results, List.of(), INFO);

        assertThat(row(summary, "TEST", "M5")).contains("| 1000 ms | 1000 ms |");
        assertThat(summary).contains("## Lần gọi đầu tiên (nguội)").contains("| G01 | M5 | 6000 ms |");
    }

    @Test
    void accessViolationsAndFailedChecksAreCalledOut() {
        EvalResult leaked = withAccess(answered("G01", EvalVariant.M5, Split.TEST, List.of(), List.of(), 900L, false), 2);
        EvalResult failed = withFailures(answered("P01", EvalVariant.M5, Split.TEST, List.of(), List.of(), 900L, false),
                List.of("thiếu «have lived»"));

        String summary = EvalReport.summary(List.of(leaked, failed), List.of(), INFO);

        assertThat(summary).contains("trái quyền (tài liệu khóa học hoặc file đính kèm trả về cho người không có khóa "
                + "học nào): **2**");
        assertThat(summary).contains("| P01 | M5 | thiếu «have lived» |");
    }

    @Test
    void humanGradesAreSummarisedPerVariantAndBlanksAreNotCounted() {
        List<EvalResult> results = List.of(grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 900L),
                grammar("G02", EvalVariant.M5, Split.TEST, 1, true, 900L),
                grammar("G03", EvalVariant.M5, Split.TEST, 1, true, 900L));
        List<Grade> grades = List.of(new Grade("G01", EvalVariant.M5, true, true, true),
                new Grade("G02", EvalVariant.M5, false, true, null),
                new Grade("G03", EvalVariant.M5, null, null, null));

        String summary = EvalReport.summary(results, grades, INFO);

        assertThat(summary).contains("| M5 | 50.0% (N=2) | 100.0% (N=2) | 100.0% (N=1) |");
    }

    @Test
    void aGradingSheetWithTrickyAnswersIsFilledInAndReadBack() {
        EvalResult tricky = withAnswer(grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 900L),
                "Dùng \"have\", rồi V3.\nVí dụ: I have lived here.");
        String sheet = EvalReport.gradingSheet(List.of(tricky));

        List<List<String>> rows = EvalCsv.parse(sheet);

        assertThat(rows.get(0)).containsExactly("case_id", "variant", "category", "split", "expected", "rubric",
                "question", "answer", "cited_sources", "auto_checks", "correct", "faithful", "cefr_ok");
        assertThat(rows).hasSize(2);
        assertThat(rows.get(1)).hasSameSizeAs(rows.get(0));
        assertThat(rows.get(1).get(7)).isEqualTo("Dùng \"have\", rồi V3.\nVí dụ: I have lived here.");
        assertThat(rows.get(1).subList(10, 13)).containsExactly("", "", "");

        String filledIn = sheet.substring(0, sheet.lastIndexOf(",,,")) + ",1,0,1\r\n";
        assertThat(EvalGrades.parse(filledIn)).containsExactly(new Grade("G01", EvalVariant.M5, true, false, true));
    }

    @Test
    void aFilledSheetIsReadBackByColumnName() {
        String sheet = "variant,case_id,extra,faithful,correct,cefr_ok\r\n"
                + "M5,G01,\"a, b\",1,0,\r\n"
                + "M4,G02,x,,1,1\r\n";

        assertThat(EvalGrades.parse(sheet)).containsExactly(new Grade("G01", EvalVariant.M5, false, true, null),
                new Grade("G02", EvalVariant.M4, true, null, true));
    }

    @Test
    void aGradeThatIsNotOneOrZeroIsRejectedInsteadOfGuessed() {
        String sheet = "case_id,variant,correct,faithful,cefr_ok\r\nG01,M5,yes,1,1\r\n";

        assertThatThrownBy(() -> EvalGrades.parse(sheet)).hasMessageContaining("yes");
    }

    @Test
    void resultsSurviveBeingWrittenAndRead(@TempDir Path dir) throws IOException {
        List<EvalResult> results = List.of(grammar("G01", EvalVariant.M5, Split.TEST, 1, true, 900L));

        EvalReport.write(dir, results, INFO);

        assertThat(EvalReport.read(dir.resolve("results.json"))).isEqualTo(results);
        assertThat(EvalReport.readInfo(dir.resolve("run-info.json"))).isEqualTo(INFO);
        assertThat(Files.readString(dir.resolve("summary.md"))).contains("# Kết quả đánh giá gia sư AI");
        assertThat(Files.readString(dir.resolve("results.csv"))).contains("G01,M5,GRAMMAR,TEST");
    }

    @Test
    void environmentSettingsAreReadFromTheSameVariablesAsTheApplication() {
        var properties = EvalEnvironment.properties(Map.of("TUTOR_ANSWER_PROVIDER", "gemini",
                "SPEAKING_OPENAI_BASE_URL", "https://example.openai.azure.com/openai/v1",
                "SPEAKING_OPENAI_API_KEY", "k", "TUTOR_OPENAI_MODEL", "gpt-x"));

        assertThat(properties.getAnswerProvider()).isEqualTo(Provider.GEMINI);
        assertThat(properties.getEmbeddingProvider()).isEqualTo(Provider.OPENAI);
        assertThat(properties.getOpenai().getBaseUrl()).isEqualTo("https://example.openai.azure.com/openai/v1");
        assertThat(properties.getOpenai().getApiKey()).isEqualTo("k");
        assertThat(properties.getOpenai().getModel()).isEqualTo("gpt-x");
        assertThat(properties.getOpenai().getEmbeddingModel()).isEqualTo("text-embedding-3-small");
    }

    private static String row(String summary, String split, String variant) {
        String section = summary.substring(summary.indexOf("## Bộ " + split));
        int start = section.indexOf("| " + variant + " |");
        return section.substring(start, section.indexOf('\n', start));
    }

    private static EvalResult grammar(String id, EvalVariant variant, Split split, int goldRank, boolean cited,
            Long firstText) {
        return grammar(id, variant, split, goldRank, cited, firstText, false);
    }

    private static EvalResult grammar(String id, EvalVariant variant, Split split, int goldRank, boolean cited,
            Long firstText, boolean cold) {
        List<SourceRef> sources = goldRank == 0
                ? List.of(new SourceRef(1, KbSourceType.GRAMMAR_POINT, "ARTICLES", "Articles"))
                : java.util.stream.IntStream.rangeClosed(1, goldRank).mapToObj(n -> n == goldRank
                        ? new SourceRef(n, KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT", "Present perfect")
                        : new SourceRef(n, KbSourceType.GRAMMAR_POINT, "ARTICLES", "Articles")).toList();
        List<CitationRef> citations = cited
                ? List.of(new CitationRef(Math.max(goldRank, 1), KbSourceType.GRAMMAR_POINT, "PRESENT_PERFECT"))
                : List.of();
        return answered(id, variant, split, sources, citations, firstText, cold);
    }

    private static EvalResult answered(String id, EvalVariant variant, Split split, List<SourceRef> sources,
            List<CitationRef> citations, Long firstText, boolean cold) {
        Category category = id.startsWith("P") ? Category.PERSONALIZED : Category.GRAMMAR;
        return new EvalResult(id, category, split, Role.STUDENT, Expected.ANSWER, "Khi nào dùng present perfect?",
                "rubric", category == Category.GRAMMAR ? List.of(PERFECT) : List.of(), category == Category.PERSONALIZED,
                variant, false, null, sources, "Câu trả lời.", citations, List.of(), List.of(), 50, firstText,
                firstText + 200, 900, 120, cold, 0);
    }

    private static EvalResult withAccess(EvalResult base, int violations) {
        return new EvalResult(base.caseId(), base.category(), base.split(), base.role(), base.expected(),
                base.question(), base.rubric(), base.gold(), base.checked(), base.variant(), base.skipped(),
                base.error(), base.sources(), base.answer(), base.citations(), base.actionIds(), base.checkFailures(),
                base.retrievalMillis(), base.firstTextMillis(), base.totalMillis(), base.inputTokens(),
                base.outputTokens(), base.cold(), violations);
    }

    private static EvalResult withFailures(EvalResult base, List<String> failures) {
        return new EvalResult(base.caseId(), base.category(), base.split(), base.role(), base.expected(),
                base.question(), base.rubric(), base.gold(), base.checked(), base.variant(), base.skipped(),
                base.error(), base.sources(), base.answer(), base.citations(), base.actionIds(), failures,
                base.retrievalMillis(), base.firstTextMillis(), base.totalMillis(), base.inputTokens(),
                base.outputTokens(), base.cold(), base.accessViolations());
    }

    private static EvalResult withAnswer(EvalResult base, String answer) {
        return new EvalResult(base.caseId(), base.category(), base.split(), base.role(), base.expected(),
                base.question(), base.rubric(), base.gold(), base.checked(), base.variant(), base.skipped(),
                base.error(), base.sources(), answer, base.citations(), base.actionIds(), base.checkFailures(),
                base.retrievalMillis(), base.firstTextMillis(), base.totalMillis(), base.inputTokens(),
                base.outputTokens(), base.cold(), base.accessViolations());
    }
}
