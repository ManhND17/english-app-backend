package com.example.english_app.service.practice;

import com.example.english_app.service.tutor.TutorText;
import com.example.english_app.service.tutor.port.ExercisePort;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TutorExerciseAdapter implements ExercisePort {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public Optional<ResultItem> submittedItem(long studentId, long attemptId, long itemId) {
        return jdbc.query("""
                SELECT e.id AS exercise_id, e.title, gp.name_en AS grammar_name, i.prompt::text AS prompt,
                       i.options::text AS options, i.expected_answer, i.explanation_vi, a.answer, a.is_correct
                FROM skill_exercise_attempts t
                JOIN skill_exercise_attempt_answers a ON a.attempt_id = t.id AND a.item_id = :itemId
                JOIN skill_exercise_items i ON i.id = a.item_id
                JOIN skill_exercises e ON e.id = t.exercise_id
                LEFT JOIN grammar_points gp ON gp.id = e.grammar_point_id
                WHERE t.id = :attemptId AND t.student_id = :studentId AND t.status = 'SUBMITTED'
                """, new MapSqlParameterSource("attemptId", attemptId).addValue("itemId", itemId)
                        .addValue("studentId", studentId),
                (row, n) -> new ResultItem(row.getLong("exercise_id"), row.getString("title"),
                        row.getString("grammar_name"), question(row.getString("prompt"), row.getString("options")),
                        row.getString("answer"), row.getString("expected_answer"), row.getBoolean("is_correct"),
                        row.getString("explanation_vi")))
                .stream().findFirst();
    }

    @Override
    public Set<Long> submittedExercises(long studentId, Collection<Long> exerciseIds) {
        if (exerciseIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT exercise_id FROM skill_exercise_attempts
                WHERE student_id = :studentId AND status = 'SUBMITTED' AND exercise_id IN (:exerciseIds)
                """, new MapSqlParameterSource("studentId", studentId).addValue("exerciseIds", exerciseIds),
                Long.class));
    }

    private static String question(String promptJson, String optionsJson) {
        List<String> parts = new ArrayList<>(TutorText.strings(promptJson));
        List<String> options = TutorText.strings(optionsJson);
        if (!options.isEmpty()) {
            parts.add("(" + String.join(" · ", options) + ")");
        }
        return TutorText.shorten(String.join(" ", parts), 600);
    }
}
