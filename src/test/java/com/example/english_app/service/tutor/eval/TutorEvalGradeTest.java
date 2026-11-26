package com.example.english_app.service.tutor.eval;

import com.example.english_app.service.tutor.eval.EvalGrades.Grade;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Adds the people's grades to a finished run: fill the last three columns of grading-sheet.csv with 1 or 0, then
 * {@code ./mvnw test -Dtest=TutorEvalGradeTest -Dtutor.eval.grade=target/tutor-eval/<run>} writes summary-graded.md
 * next to it.
 */
@EnabledIfSystemProperty(named = "tutor.eval.grade", matches = ".+")
class TutorEvalGradeTest {

    @Test
    void writesTheSummaryWithTheGrades() throws Exception {
        Path dir = Path.of(System.getProperty("tutor.eval.grade"));
        List<Grade> grades = EvalGrades.parse(Files.readString(dir.resolve("grading-sheet.csv"),
                StandardCharsets.UTF_8));
        String summary = EvalReport.summary(EvalReport.read(dir.resolve("results.json")), grades,
                EvalReport.readInfo(dir.resolve("run-info.json")));
        Files.writeString(dir.resolve("summary-graded.md"), summary, StandardCharsets.UTF_8);
        System.out.println("[eval] " + dir.resolve("summary-graded.md").toAbsolutePath());
    }
}
