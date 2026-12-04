package com.example.english_app.repository.leaderboard;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Back-office reads and the exclusion list; the learner-facing queries live in GlobalLeaderboardRepository. */
@Repository
@RequiredArgsConstructor
public class AdminLeaderboardStore {

    public record RankedStudent(long userId, String fullName, String email, String avatarUrl,
                                long score, int rank, long totalParticipants, long matched) {
    }

    public record Exclusion(long userId, String fullName, String email, String reason, String excludedByName,
                            LocalDateTime createdAt) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    /** A page of the ranking; {@code search} matches name or email and never changes anyone's rank. */
    @Transactional(readOnly = true)
    public List<RankedStudent> page(String metric, LocalDate from, LocalDate to, String search, int limit, int offset) {
        return jdbc.query(LeaderboardSql.RANKED_CTE + """
                SELECT r.student_id, u.full_name, u.email, u.avatar_url, r.score, r.rnk, r.total,
                       COUNT(*) OVER () AS matched
                FROM ranked r
                JOIN users u ON u.id = r.student_id
                WHERE :search = '' OR u.full_name ILIKE :like ESCAPE '\\' OR u.email ILIKE :like ESCAPE '\\'
                ORDER BY r.pos
                LIMIT :limit OFFSET :offset
                """, new MapSqlParameterSource()
                .addValue("metric", metric).addValue("from", from).addValue("to", to)
                .addValue("search", search).addValue("like", "%" + escapeLike(search) + "%")
                .addValue("limit", limit).addValue("offset", offset),
                (rs, i) -> new RankedStudent(rs.getLong("student_id"), rs.getString("full_name"), rs.getString("email"),
                        rs.getString("avatar_url"), rs.getLong("score"), rs.getInt("rnk"), rs.getLong("total"),
                        rs.getLong("matched")));
    }

    @Transactional(readOnly = true)
    public List<Exclusion> exclusions() {
        return jdbc.query("""
                SELECT e.user_id, u.full_name, u.email, e.reason, a.full_name AS excluded_by_name, e.created_at
                FROM leaderboard_exclusions e
                JOIN users u ON u.id = e.user_id
                LEFT JOIN users a ON a.id = e.excluded_by
                ORDER BY e.created_at DESC
                """, new MapSqlParameterSource(),
                (rs, i) -> new Exclusion(rs.getLong("user_id"), rs.getString("full_name"), rs.getString("email"),
                        rs.getString("reason"), rs.getString("excluded_by_name"),
                        rs.getTimestamp("created_at").toLocalDateTime()));
    }

    /** Updates the reason when the account is already excluded, so repeating the request is harmless. */
    @Transactional
    public void exclude(long userId, String reason, long adminId) {
        jdbc.update("""
                INSERT INTO leaderboard_exclusions (user_id, reason, excluded_by)
                VALUES (:userId, :reason, :adminId)
                ON CONFLICT (user_id) DO UPDATE SET reason = EXCLUDED.reason, excluded_by = EXCLUDED.excluded_by
                """, new MapSqlParameterSource().addValue("userId", userId).addValue("reason", reason)
                .addValue("adminId", adminId));
    }

    @Transactional
    public boolean include(long userId) {
        return jdbc.update("DELETE FROM leaderboard_exclusions WHERE user_id = :userId",
                new MapSqlParameterSource("userId", userId)) > 0;
    }

    public static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
