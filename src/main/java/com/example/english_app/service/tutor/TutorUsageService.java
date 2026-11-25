package com.example.english_app.service.tutor;

import com.example.english_app.dto.response.tutor.TutorUsageResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.TutorDocumentRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TutorUsageService {

    static final int MAX_DAYS = 366;
    private static final String TOKENS = """
            COALESCE(sum(m.input_tokens), 0) AS input_tokens, COALESCE(sum(m.output_tokens), 0) AS output_tokens
            """;

    private final JdbcTemplate jdbc;
    private final TutorDocumentRepository documents;

    @Transactional(readOnly = true)
    public TutorUsageResponse usage(LocalDate from, LocalDate to) {
        if (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw new AppException(ErrorCode.VALIDATION_FAILED, "Khoảng thời gian không hợp lệ (tối đa 366 ngày)");
        }
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<TutorUsageResponse.Day> days = jdbc.query("""
                SELECT CAST(m.created_at AS date) AS day,
                       count(*) FILTER (WHERE m.role = 'USER' AND m.mode = 'ASK') AS questions,
                       count(*) FILTER (WHERE m.role = 'USER' AND m.mode = 'SUMMARY') AS summaries,
                       count(*) FILTER (WHERE m.role = 'ASSISTANT' AND m.status = 'FAILED') AS failed,
                """ + TOKENS + """
                FROM ai_message m
                WHERE m.created_at >= ? AND m.created_at < ?
                GROUP BY 1 ORDER BY 1
                """, (row, n) -> new TutorUsageResponse.Day(row.getDate("day").toLocalDate(),
                row.getLong("questions"), row.getLong("summaries"), row.getLong("input_tokens"),
                row.getLong("output_tokens"), row.getLong("failed")), start, end);
        List<TutorUsageResponse.RoleUsage> byRole = jdbc.query("""
                SELECT u.role, count(*) FILTER (WHERE m.role = 'USER') AS questions,
                """ + TOKENS + """
                FROM ai_message m
                JOIN ai_conversation c ON c.id = m.conversation_id
                JOIN users u ON u.id = c.user_id
                WHERE m.created_at >= ? AND m.created_at < ?
                GROUP BY u.role ORDER BY u.role
                """, (row, n) -> new TutorUsageResponse.RoleUsage(row.getString("role"), row.getLong("questions"),
                row.getLong("input_tokens"), row.getLong("output_tokens")), start, end);
        List<TutorUsageResponse.TopUser> topUsers = jdbc.query("""
                SELECT u.id, u.full_name, u.role, count(*) FILTER (WHERE m.role = 'USER') AS questions,
                """ + TOKENS + """
                FROM ai_message m
                JOIN ai_conversation c ON c.id = m.conversation_id
                JOIN users u ON u.id = c.user_id
                WHERE m.created_at >= ? AND m.created_at < ?
                GROUP BY u.id, u.full_name, u.role
                ORDER BY questions DESC, u.id
                LIMIT 10
                """, (row, n) -> new TutorUsageResponse.TopUser(row.getLong("id"), row.getString("full_name"),
                row.getString("role"), row.getLong("questions"), row.getLong("input_tokens"),
                row.getLong("output_tokens")), start, end);
        Map<String, Object> answers = jdbc.queryForMap("""
                SELECT count(*) AS total, count(*) FILTER (WHERE status = 'FAILED') AS failed
                FROM ai_message WHERE role = 'ASSISTANT' AND created_at >= ? AND created_at < ?
                """, start, end);
        long total = ((Number) answers.get("total")).longValue();
        long failed = ((Number) answers.get("failed")).longValue();
        Map<String, Long> documentStatuses = new LinkedHashMap<>();
        for (Object[] row : documents.countByStatus()) {
            documentStatuses.put(row[0].toString(), ((Number) row[1]).longValue());
        }
        return new TutorUsageResponse(from, to, days, byRole, topUsers, total == 0 ? 0 : (double) failed / total,
                documentStatuses);
    }
}
