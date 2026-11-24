package com.example.english_app.repository.admin;

import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AdminAuditTarget;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class AdminAuditStore {

    /**
     * @param targetLabel for a user target, that user's current name (null once the account is gone); otherwise the
     *                    name stored when the action was recorded
     */
    public record Entry(long id, LocalDateTime createdAt, Long actorId, String actorName, AdminAuditAction action,
                        AdminAuditTarget targetType, Long targetId, String targetLabel, String detail) {
    }

    /** Null fields do not filter; [from, to) on created_at. */
    public record Filter(Long actorId, AdminAuditAction action, AdminAuditTarget targetType, Long targetId,
                         LocalDateTime from, LocalDateTime to) {
    }

    private static final String WHERE = """
            WHERE (CAST(:actorId AS bigint) IS NULL OR l.actor_id = :actorId)
              AND (CAST(:action AS varchar) IS NULL OR l.action = :action)
              AND (CAST(:targetType AS varchar) IS NULL OR l.target_type = :targetType)
              AND (CAST(:targetId AS bigint) IS NULL OR l.target_id = :targetId)
              AND (CAST(:from AS timestamp) IS NULL OR l.created_at >= :from)
              AND (CAST(:to AS timestamp) IS NULL OR l.created_at < :to)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public void insert(Long actorId, AdminAuditAction action, Long targetId, String targetLabel, String detail,
                       LocalDateTime at) {
        jdbc.update("""
                INSERT INTO admin_audit_logs (actor_id, action, target_type, target_id, target_label, detail, created_at)
                VALUES (:actorId, :action, :targetType, :targetId, :targetLabel, :detail, :at)
                """, new MapSqlParameterSource()
                .addValue("actorId", actorId).addValue("action", action.name())
                .addValue("targetType", action.target().name()).addValue("targetId", targetId)
                .addValue("targetLabel", truncate(targetLabel, 200)).addValue("detail", truncate(detail, 500))
                .addValue("at", at));
    }

    /** Newest first. */
    public List<Entry> page(Filter filter, int limit, long offset) {
        return jdbc.query("""
                SELECT l.id, l.created_at, l.actor_id, a.full_name AS actor_name, l.action, l.target_type,
                       l.target_id, l.detail,
                       CASE WHEN l.target_type = 'USER' THEN t.full_name ELSE l.target_label END AS target_label
                FROM admin_audit_logs l
                LEFT JOIN users a ON a.id = l.actor_id
                LEFT JOIN users t ON l.target_type = 'USER' AND t.id = l.target_id AND t.deleted_at IS NULL
                """ + WHERE + """
                ORDER BY l.created_at DESC, l.id DESC
                LIMIT :limit OFFSET :offset
                """, params(filter).addValue("limit", limit).addValue("offset", offset),
                (rs, i) -> new Entry(rs.getLong("id"), rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getObject("actor_id", Long.class), rs.getString("actor_name"),
                        AdminAuditAction.valueOf(rs.getString("action")),
                        AdminAuditTarget.valueOf(rs.getString("target_type")),
                        rs.getObject("target_id", Long.class), rs.getString("target_label"), rs.getString("detail")));
    }

    public long count(Filter filter) {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_logs l " + WHERE, params(filter), Long.class);
        return total != null ? total : 0;
    }

    private static MapSqlParameterSource params(Filter filter) {
        return new MapSqlParameterSource()
                .addValue("actorId", filter.actorId())
                .addValue("action", filter.action() != null ? filter.action().name() : null)
                .addValue("targetType", filter.targetType() != null ? filter.targetType().name() : null)
                .addValue("targetId", filter.targetId())
                .addValue("from", filter.from())
                .addValue("to", filter.to());
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
