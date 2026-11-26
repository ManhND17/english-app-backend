package com.example.english_app.service.tutor.eval;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.service.tutor.EmbeddingClient;
import com.example.english_app.service.tutor.KnowledgeRetriever;
import com.example.english_app.service.tutor.TutorAnswerVerifier;
import com.example.english_app.service.tutor.TutorLlmClient;
import com.example.english_app.service.tutor.TutorMetrics;
import com.example.english_app.service.tutor.TutorPromptBuilder;
import com.example.english_app.service.tutor.eval.EvalReport.RunInfo;
import com.example.english_app.service.tutor.port.CourseAccessPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The live evaluation of docs/ai_tutor/eval: real search and a real model, over an index that is already built. It
 * costs model calls and takes minutes, so it only runs on request:
 *
 * <pre>
 * ./mvnw test -Dtest=TutorEvalLiveRunTest -Dtutor.eval.run=true [-Dtutor.eval.variants=M1,M3,M5]
 *     [-Dtutor.eval.limit=5] [-Dtutor.eval.out=target/tutor-eval/run1] [-Dtutor.eval.note="prompt v3"]
 * </pre>
 *
 * Settings come from the tutor environment variables (TUTOR_OPENAI_*, TUTOR_GEMINI_*, ...), and the database from
 * EVAL_DB_URL, EVAL_DB_USER and EVAL_DB_PASSWORD. The run only reads, but it uses the real model and database of the
 * environment it is pointed at: use the local or staging ones, never production.
 */
@EnabledIfSystemProperty(named = "tutor.eval.run", matches = "true")
class TutorEvalLiveRunTest {

    private static final List<Path> DATASETS = List.of(Path.of("docs", "ai_tutor", "eval", "dataset-v1.json"),
            Path.of("docs", "ai_tutor", "eval", "security-v1.json"));

    @Test
    void runsTheDatasetThroughEveryVariant() throws Exception {
        TutorProperties properties = EvalEnvironment.properties(System.getenv());
        ObjectMapper mapper = new ObjectMapper();
        String url = env("EVAL_DB_URL", env("ONBOARDING_TEST_JDBC_URL", null));
        if (url == null) {
            throw new IllegalStateException("Set EVAL_DB_URL (the database holding the tutor's index)");
        }
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url, env("EVAL_DB_USER", "postgres"),
                env("EVAL_DB_PASSWORD", "postgres"));
        KbChunkStore store = new KbChunkStore(new NamedParameterJdbcTemplate(dataSource),
                new TransactionTemplate(new DataSourceTransactionManager(dataSource)), properties);
        CourseAccessPort noCourses = (userId, role) -> Set.of();
        KnowledgeRetriever retriever = new KnowledgeRetriever(store, new EmbeddingClient(properties, mapper),
                noCourses, new TutorMetrics(new SimpleMeterRegistry(), properties));
        TutorEvalRunner runner = new TutorEvalRunner(retriever, new TutorPromptBuilder(),
                new TutorLlmClient(properties, mapper), new TutorAnswerVerifier(mapper));

        List<EvalCase> cases = EvalDataset.loadAll(DATASETS);
        int limit = Integer.getInteger("tutor.eval.limit", cases.size());
        List<EvalResult> results = runner.run(cases.subList(0, Math.min(limit, cases.size())), variants(),
                new TutorEvalRunner.Config(-1, Duration.ofSeconds(90)),
                result -> System.out.println("[eval] " + result.caseId() + " " + result.variant()
                        + (result.skipped() ? " skipped" : result.error() != null ? " ERROR " + result.error()
                                : " ok " + result.totalMillis() + " ms")));

        Path out = Path.of(System.getProperty("tutor.eval.out", "target/tutor-eval/"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))));
        EvalReport.write(out, results, new RunInfo("1", properties.answerModel(), properties.embeddingModelId(),
                LocalDateTime.now().toString(), System.getProperty("tutor.eval.note", "")));
        System.out.println("[eval] results in " + out.toAbsolutePath());
    }

    private static List<EvalVariant> variants() {
        String chosen = System.getProperty("tutor.eval.variants");
        return chosen == null || chosen.isBlank() ? List.of(EvalVariant.values())
                : Arrays.stream(chosen.split(",")).map(name -> EvalVariant.valueOf(name.strip())).toList();
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
