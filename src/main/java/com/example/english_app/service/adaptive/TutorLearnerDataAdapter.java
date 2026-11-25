package com.example.english_app.service.adaptive;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.tutor.TutorText;
import com.example.english_app.service.tutor.port.LearnerDataPort;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TutorLearnerDataAdapter implements LearnerDataPort {

    private static final int MISTAKE_DAYS = 30;

    private final JdbcTemplate jdbc;

    @Override
    public LearnerSnapshot snapshot(long studentId) {
        LocalDateTime now = AppTimeZone.now();
        Map<String, Object> profile = jdbc.queryForList(
                "SELECT cefr_level, overall_mastery FROM learner_profiles WHERE student_id = ?", studentId)
                .stream().findFirst().orElse(Map.of());
        List<SkillLevel> skills = jdbc.query("""
                SELECT skill, mastery FROM learner_skill_states
                WHERE student_id = ? AND mastery IS NOT NULL
                ORDER BY mastery, skill
                LIMIT 3
                """, (row, n) -> new SkillLevel(row.getString("skill"), row.getDouble("mastery")), studentId);
        List<GrammarErrors> grammarErrors = jdbc.query("""
                SELECT gp.code, gp.name_vi, count(*) AS total, count(*) FILTER (WHERE NOT a.is_correct) AS wrong
                FROM skill_exercise_attempt_answers a
                JOIN skill_exercise_attempts t ON t.id = a.attempt_id
                JOIN skill_exercises e ON e.id = t.exercise_id
                JOIN grammar_points gp ON gp.id = e.grammar_point_id
                WHERE t.student_id = ? AND t.submitted_at >= ?
                GROUP BY gp.code, gp.name_vi
                HAVING count(*) FILTER (WHERE NOT a.is_correct) > 0
                ORDER BY count(*) FILTER (WHERE NOT a.is_correct)::float / count(*) DESC, gp.code
                LIMIT 3
                """, (row, n) -> new GrammarErrors(row.getString("code"), row.getString("name_vi"),
                row.getInt("wrong"), row.getInt("total")), studentId, now.minusDays(MISTAKE_DAYS));
        List<Mistake> mistakes = jdbc.query("""
                SELECT e.id AS exercise_id, e.title, gp.code, i.prompt::text AS prompt, i.options::text AS options,
                       i.expected_answer, a.answer
                FROM skill_exercise_attempt_answers a
                JOIN skill_exercise_attempts t ON t.id = a.attempt_id
                JOIN skill_exercise_items i ON i.id = a.item_id
                JOIN skill_exercises e ON e.id = t.exercise_id
                LEFT JOIN grammar_points gp ON gp.id = e.grammar_point_id
                WHERE t.student_id = ? AND NOT a.is_correct AND t.submitted_at IS NOT NULL
                ORDER BY t.submitted_at DESC, i.position
                LIMIT 5
                """, (row, n) -> new Mistake(row.getLong("exercise_id"), row.getString("title"),
                row.getString("code"), question(row.getString("prompt"), row.getString("options")),
                row.getString("answer"), row.getString("expected_answer")), studentId);
        Map<String, Integer> wordsByStatus = new LinkedHashMap<>();
        jdbc.query("""
                SELECT status, count(*) AS words FROM student_vocabulary_progress
                WHERE student_id = ? GROUP BY status ORDER BY status
                """, row -> {
            wordsByStatus.put(row.getString("status"), row.getInt("words"));
        }, studentId);
        Integer due = jdbc.queryForObject("""
                SELECT count(*) FROM student_vocabulary_progress
                WHERE student_id = ? AND next_review_at <= ? AND status <> 'NEW'
                """, Integer.class, studentId, now);
        List<HardWord> hardestWords = jdbc.query("""
                SELECT v.id, v.word, p.incorrect_count
                FROM student_vocabulary_progress p JOIN vocabulary v ON v.id = p.vocabulary_id
                WHERE p.student_id = ? AND p.incorrect_count > 0
                ORDER BY p.incorrect_count DESC, v.word
                LIMIT 5
                """, (row, n) -> new HardWord(row.getLong("id"), row.getString("word"), row.getInt("incorrect_count")),
                studentId);
        List<PlanItem> plan = jdbc.query("""
                SELECT i.title, i.status
                FROM today_plan_items i JOIN today_plans p ON p.id = i.plan_id
                WHERE p.student_id = ? AND p.plan_date = ? AND i.last_included_revision = p.revision
                ORDER BY i.position
                """, (row, n) -> new PlanItem(row.getString("title"), row.getString("status")),
                studentId, now.toLocalDate());
        return new LearnerSnapshot(
                (String) profile.get("cefr_level"),
                profile.get("overall_mastery") instanceof Number mastery ? mastery.doubleValue() : null,
                skills, grammarErrors, mistakes, wordsByStatus, due == null ? 0 : due, hardestWords, plan);
    }

    private static String question(String promptJson, String optionsJson) {
        List<String> parts = new ArrayList<>(TutorText.strings(promptJson));
        List<String> options = TutorText.strings(optionsJson);
        if (!options.isEmpty()) {
            parts.add("(" + String.join(" · ", options) + ")");
        }
        return TutorText.shorten(String.join(" ", parts), 300);
    }
}
