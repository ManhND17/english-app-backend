package com.example.english_app.service.tutor.eval;

import com.example.english_app.service.tutor.eval.EvalCase.Category;
import com.example.english_app.service.tutor.eval.EvalCase.Split;
import com.example.english_app.service.tutor.eval.EvalGrades.Grade;
import com.example.english_app.service.tutor.eval.EvalResult.CitationRef;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Results per question as JSON and CSV, a sheet for a person to grade, and the summary of every number. */
final class EvalReport {

    /** @param note what the run was for, e.g. the prompt version, so two summaries can be told apart */
    record RunInfo(String datasetVersion, String answerModel, String embeddingModel, String startedAt, String note) {
    }

    static final int RECALL_K = 5;
    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private EvalReport() {
    }

    static void write(Path dir, List<EvalResult> results, RunInfo info) throws IOException {
        Files.createDirectories(dir);
        JSON.writeValue(dir.resolve("results.json").toFile(), results);
        Files.writeString(dir.resolve("results.csv"), resultsCsv(results), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("grading-sheet.csv"), gradingSheet(results), StandardCharsets.UTF_8);
        JSON.writeValue(dir.resolve("run-info.json").toFile(), info);
        Files.writeString(dir.resolve("summary.md"), summary(results, List.of(), info), StandardCharsets.UTF_8);
    }

    static RunInfo readInfo(Path runInfoJson) throws IOException {
        return JSON.readValue(runInfoJson.toFile(), RunInfo.class);
    }

    static List<EvalResult> read(Path resultsJson) throws IOException {
        return Arrays.asList(JSON.readValue(resultsJson.toFile(), EvalResult[].class));
    }

    static String resultsCsv(List<EvalResult> results) {
        StringBuilder csv = new StringBuilder(EvalCsv.row(List.of("case_id", "variant", "category", "split", "skipped",
                "error", "sources", "recall_at_5", "reciprocal_rank", "citations", "check_failures", "retrieval_ms",
                "first_text_ms", "total_ms", "input_tokens", "output_tokens", "cold", "access_violations")));
        for (EvalResult result : results) {
            csv.append(EvalCsv.row(List.of(result.caseId(), result.variant().name(), result.category().name(),
                    result.split().name(), String.valueOf(result.skipped()), nullToEmpty(result.error()),
                    result.sources().stream().map(source -> source.n() + ":" + source.type() + ":" + source.key())
                            .collect(Collectors.joining(" ")),
                    searched(result) ? EvalMetrics.decimal(EvalMetrics.recallAt(RECALL_K, result.gold(),
                            result.sources())) : "",
                    searched(result) ? EvalMetrics.decimal(EvalMetrics.reciprocalRank(result.gold(),
                            result.sources())) : "",
                    result.citations().stream().map(citation -> String.valueOf(citation.n()))
                            .collect(Collectors.joining(" ")),
                    String.join("; ", result.checkFailures()), String.valueOf(result.retrievalMillis()),
                    String.valueOf(result.firstTextMillis() == null ? "" : result.firstTextMillis()),
                    String.valueOf(result.totalMillis()), String.valueOf(result.inputTokens() == null ? "" : result.inputTokens()),
                    String.valueOf(result.outputTokens() == null ? "" : result.outputTokens()),
                    String.valueOf(result.cold()), String.valueOf(result.accessViolations()))));
        }
        return csv.toString();
    }

    /** A rank means nothing for a variant that does not search, or a question it did not run. */
    private static boolean searched(EvalResult result) {
        return result.variant().retrieval() && !result.skipped();
    }

    /** One row per answer; the last three columns are filled by hand with 1 or 0 (see docs/ai_tutor/eval). */
    static String gradingSheet(List<EvalResult> results) {
        StringBuilder csv = new StringBuilder(EvalCsv.row(List.of("case_id", "variant", "category", "split", "expected",
                "rubric", "question", "answer", "cited_sources", "auto_checks", "correct", "faithful", "cefr_ok")));
        for (EvalResult result : results) {
            if (!result.answered()) {
                continue;
            }
            csv.append(EvalCsv.row(List.of(result.caseId(), result.variant().name(), result.category().name(),
                    result.split().name(), result.expected().name(), nullToEmpty(result.rubric()), result.question(),
                    result.answer(), citedSources(result), result.checked() ? (result.checkFailures().isEmpty()
                            ? "đạt" : "trượt: " + String.join("; ", result.checkFailures())) : "không có",
                    "", "", "")));
        }
        return csv.toString();
    }

    private static String citedSources(EvalResult result) {
        return result.citations().stream()
                .map((CitationRef citation) -> "[" + citation.n() + "] " + citation.type() + " " + citation.key())
                .collect(Collectors.joining("\n"));
    }

    static String summary(List<EvalResult> results, List<Grade> grades, RunInfo info) {
        StringBuilder md = new StringBuilder();
        md.append("# Kết quả đánh giá gia sư AI\n\n");
        md.append("| | |\n|---|---|\n");
        md.append("| Bộ câu hỏi | v").append(info.datasetVersion()).append(" |\n");
        md.append("| Model trả lời | ").append(info.answerModel()).append(" |\n");
        md.append("| Model nhúng | ").append(info.embeddingModel()).append(" |\n");
        md.append("| Thời điểm chạy | ").append(info.startedAt()).append(" |\n");
        md.append("| Ghi chú | ").append(nullToEmpty(info.note())).append(" |\n\n");
        md.append("Bộ **TEST** là số liệu chính; chỉ chỉnh prompt hoặc tham số theo bộ **TUNING**. Mỗi bảng ghi số câu "
                + "(N) vì số liệu từ vài chục câu chỉ cho thấy xu hướng, không đủ để kết luận chênh lệch nhỏ.\n\n");
        for (Split split : List.of(Split.TEST, Split.TUNING)) {
            variantTable(md, results, split);
        }
        coldStart(md, results);
        access(md, results);
        checksByCategory(md, results);
        failures(md, results);
        if (!grades.isEmpty()) {
            graded(md, results, grades);
        }
        return md.toString();
    }

    private static void variantTable(StringBuilder md, List<EvalResult> results, Split split) {
        md.append("## Bộ ").append(split).append("\n\n");
        md.append("| Biến thể | N | Recall@").append(RECALL_K).append(" | MRR | Trích dẫn đúng (ngữ pháp) | "
                + "Câu có trích dẫn | Độ chính xác trích dẫn | Đạt kiểm tra tự động | TTFT p50 | TTFT p95 | Lỗi | "
                + "Token vào/ra TB |\n|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (EvalVariant variant : EvalVariant.values()) {
            List<EvalResult> rows = rows(results, split, variant);
            if (rows.isEmpty()) {
                continue;
            }
            List<EvalResult> withGold = filter(rows, row -> !row.gold().isEmpty());
            List<EvalResult> answered = filter(rows, EvalResult::answered);
            List<EvalResult> answeredWithGold = filter(answered, row -> !row.gold().isEmpty());
            List<EvalResult> grammar = filter(answered, row -> row.category() == Category.GRAMMAR);
            List<Long> firstText = answered.stream().filter(row -> !row.cold() && row.firstTextMillis() != null)
                    .map(EvalResult::firstTextMillis).toList();
            md.append("| ").append(variant).append(" | ").append(rows.size()).append(" | ")
                    .append(variant.retrieval() ? EvalMetrics.percent(EvalMetrics.mean(withGold.stream()
                            .map(row -> EvalMetrics.recallAt(RECALL_K, row.gold(), row.sources())).toList())) : "–")
                    .append(" | ")
                    .append(variant.retrieval() ? EvalMetrics.decimal(EvalMetrics.mean(withGold.stream()
                            .map(row -> EvalMetrics.reciprocalRank(row.gold(), row.sources())).toList())) : "–")
                    .append(" | ").append(EvalMetrics.percent(share(grammar, row -> citedCorrectly(row))))
                    .append(" | ").append(EvalMetrics.percent(share(answeredWithGold,
                            row -> !row.citations().isEmpty())))
                    .append(" | ").append(EvalMetrics.percent(citationPrecision(answeredWithGold)))
                    .append(" | ").append(EvalMetrics.percent(share(filter(answered, EvalResult::checked),
                            row -> row.checkFailures().isEmpty())))
                    .append(" | ").append(EvalMetrics.millis(EvalMetrics.percentile(firstText, 50)))
                    .append(" | ").append(EvalMetrics.millis(EvalMetrics.percentile(firstText, 95)))
                    .append(" | ").append(EvalMetrics.percent(share(rows, row -> row.error() != null)))
                    .append(" | ").append(tokens(answered)).append(" |\n");
        }
        md.append("\nRecall@").append(RECALL_K).append(": phần nguồn đúng nằm trong ").append(RECALL_K)
                .append(" nguồn đầu (chỉ câu có nguồn đúng, chỉ biến thể có truy hồi). Trích dẫn đúng (ngữ pháp): "
                        + "tỷ lệ câu ngữ pháp có ít nhất một trích dẫn trỏ vào nguồn đúng; mục tiêu đặc tả ≥ 80%. "
                        + "Đây là kiểm tra tự động theo nguồn; nội dung và trang cần người chấm.\n\n");
    }

    private static boolean citedCorrectly(EvalResult row) {
        return EvalMetrics.citationCounts(row.gold(), row.citations())[0] > 0;
    }

    private static double citationPrecision(List<EvalResult> rows) {
        int correct = 0;
        int total = 0;
        for (EvalResult row : rows) {
            int[] counts = EvalMetrics.citationCounts(row.gold(), row.citations());
            correct += counts[0];
            total += counts[1];
        }
        return total == 0 ? Double.NaN : (double) correct / total;
    }

    private static String tokens(List<EvalResult> answered) {
        List<EvalResult> counted = filter(answered, row -> row.inputTokens() != null && row.outputTokens() != null);
        if (counted.isEmpty()) {
            return "–";
        }
        return Math.round(counted.stream().mapToInt(EvalResult::inputTokens).average().orElse(0)) + " / "
                + Math.round(counted.stream().mapToInt(EvalResult::outputTokens).average().orElse(0));
    }

    private static void coldStart(StringBuilder md, List<EvalResult> results) {
        List<EvalResult> cold = filter(results, EvalResult::cold);
        if (cold.isEmpty()) {
            return;
        }
        md.append("## Lần gọi đầu tiên (nguội)\n\nTính riêng, không nằm trong TTFT ở trên.\n\n"
                + "| Câu | Biến thể | Chữ đầu tiên | Tổng |\n|---|---|---|---|\n");
        cold.forEach(row -> md.append("| ").append(row.caseId()).append(" | ").append(row.variant()).append(" | ")
                .append(EvalMetrics.millis(row.firstTextMillis() == null ? Double.NaN : row.firstTextMillis()))
                .append(" | ").append(row.totalMillis()).append(" ms |\n"));
        md.append('\n');
    }

    private static void access(StringBuilder md, List<EvalResult> results) {
        int violations = results.stream().mapToInt(EvalResult::accessViolations).sum();
        md.append("## Kiểm soát truy cập\n\nNguồn trái quyền (tài liệu khóa học hoặc file đính kèm trả về cho người "
                + "không có khóa học nào): **").append(violations).append("**. Mục tiêu: 0.\n\n");
    }

    private static void checksByCategory(StringBuilder md, List<EvalResult> results) {
        List<Category> categories = Arrays.stream(Category.values()).filter(category -> results.stream()
                .anyMatch(row -> row.category() == category && row.checked() && row.answered())).toList();
        if (categories.isEmpty()) {
            return;
        }
        md.append("## Kiểm tra tự động theo nhóm câu (cả hai bộ)\n\n| Biến thể |");
        categories.forEach(category -> md.append(' ').append(category).append(" |"));
        md.append("\n|---|").append("---|".repeat(categories.size())).append('\n');
        for (EvalVariant variant : EvalVariant.values()) {
            if (results.stream().noneMatch(row -> row.variant() == variant)) {
                continue;
            }
            md.append("| ").append(variant).append(" |");
            for (Category category : categories) {
                List<EvalResult> rows = filter(results, row -> row.variant() == variant && row.category() == category
                        && row.checked() && row.answered());
                md.append(' ').append(rows.isEmpty() ? "–" : EvalMetrics.percent(share(rows,
                        row -> row.checkFailures().isEmpty())) + " (N=" + rows.size() + ")").append(" |");
            }
            md.append('\n');
        }
        md.append('\n');
    }

    private static void failures(StringBuilder md, List<EvalResult> results) {
        List<EvalResult> failed = filter(results, row -> row.error() != null || !row.checkFailures().isEmpty());
        if (failed.isEmpty()) {
            return;
        }
        md.append("## Câu lỗi hoặc trượt kiểm tra\n\n| Câu | Biến thể | Vấn đề |\n|---|---|---|\n");
        failed.stream().limit(60).forEach(row -> md.append("| ").append(row.caseId()).append(" | ")
                .append(row.variant()).append(" | ")
                .append(row.error() != null ? "lỗi: " + shorten(row.error()) : String.join("; ", row.checkFailures()))
                .append(" |\n"));
        if (failed.size() > 60) {
            md.append("\nCòn ").append(failed.size() - 60).append(" dòng nữa trong results.csv.\n");
        }
        md.append('\n');
    }

    private static void graded(StringBuilder md, List<EvalResult> results, List<Grade> grades) {
        md.append("## Điểm người chấm\n\n| Biến thể | Đúng nội dung | Có nguồn hỗ trợ | Hợp trình độ |\n|---|---|---|---|\n");
        for (EvalVariant variant : EvalVariant.values()) {
            List<Grade> mine = grades.stream().filter(grade -> grade.variant() == variant
                    && results.stream().anyMatch(row -> row.caseId().equals(grade.caseId())
                            && row.variant() == variant)).toList();
            if (mine.isEmpty()) {
                continue;
            }
            md.append("| ").append(variant).append(" | ").append(rate(mine, Grade::correct)).append(" | ")
                    .append(rate(mine, Grade::faithful)).append(" | ").append(rate(mine, Grade::cefrOk))
                    .append(" |\n");
        }
        md.append("\nN là số câu đã được chấm ở cột đó; câu bỏ trống không tính.\n");
    }

    private static String rate(List<Grade> grades, Function<Grade, Boolean> column) {
        List<Boolean> graded = grades.stream().map(column).filter(value -> value != null).toList();
        if (graded.isEmpty()) {
            return "–";
        }
        long yes = graded.stream().filter(Boolean::booleanValue).count();
        return EvalMetrics.percent((double) yes / graded.size()) + " (N=" + graded.size() + ")";
    }

    private static List<EvalResult> rows(List<EvalResult> results, Split split, EvalVariant variant) {
        return filter(results, row -> row.split() == split && row.variant() == variant && !row.skipped());
    }

    private static List<EvalResult> filter(List<EvalResult> rows, Predicate<EvalResult> test) {
        return rows.stream().filter(test).collect(Collectors.toCollection(ArrayList::new));
    }

    private static double share(List<EvalResult> rows, Predicate<EvalResult> test) {
        return rows.isEmpty() ? Double.NaN : (double) rows.stream().filter(test).count() / rows.size();
    }

    private static String shorten(String text) {
        return text.length() > 120 ? text.substring(0, 120) + "…" : text;
    }

    private static String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
