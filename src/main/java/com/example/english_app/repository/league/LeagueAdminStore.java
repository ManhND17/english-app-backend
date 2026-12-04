package com.example.english_app.repository.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Back-office reads of the leagues. Unlike LeagueStore these see every member, eligible or not. */
@Repository
@RequiredArgsConstructor
public class LeagueAdminStore {

    public record WeekRow(LocalDate weekStart, int members, boolean settled) {
    }

    public record TierRow(LeagueTier tier, int cohorts, int members, int promoted, int demoted, int kept) {
    }

    public record CohortRow(long id, int number, boolean settled) {
    }

    public record CohortPageRows(long total, List<CohortRow> rows) {
    }

    public record CohortAggregate(int members, long totalXp, long topXp, int promoted, int demoted) {
    }

    public record CohortInfo(long id, LocalDate weekStart, LeagueTier tier, boolean settled, int number) {
    }

    public record MemberRow(long userId, String fullName, String email, String avatarUrl, long xp,
                            LocalDateTime lastScoredAt, Integer finalRank, Long finalXp, String outcome,
                            boolean active, boolean visible, boolean excluded) {
    }

    public record StudentRow(long userId, String fullName, String email, String avatarUrl, boolean active,
                             boolean visible, boolean excluded) {
    }

    public record StudentHit(StudentRow student, LeagueTier tier, Long cohortId, Integer cohortNumber) {
    }

    public record HistoryRow(LocalDate weekStart, LeagueTier tier, long cohortId, int cohortNumber, int rank, long xp,
                             String outcome) {
    }

    private static final String COHORT_NUMBER = """
            (SELECT count(*) FROM league_cohorts c2
             WHERE c2.week_start = c.week_start AND c2.tier = c.tier AND c2.id <= c.id)
            """;

    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<WeekRow> weeks(int limit) {
        return jdbc.query("""
                SELECT c.week_start, count(m.user_id) AS members, bool_and(c.status = 'FINALIZED') AS settled
                FROM league_cohorts c LEFT JOIN league_members m ON m.cohort_id = c.id
                GROUP BY c.week_start ORDER BY c.week_start DESC LIMIT ?
                """, (rs, i) -> new WeekRow(rs.getDate("week_start").toLocalDate(), rs.getInt("members"),
                rs.getBoolean("settled")), limit);
    }

    @Transactional(readOnly = true)
    public boolean isSettled(LocalDate weekStart) {
        Boolean settled = jdbc.queryForObject(
                "SELECT bool_and(status = 'FINALIZED') FROM league_cohorts WHERE week_start = ?", Boolean.class,
                Date.valueOf(weekStart));
        return Boolean.TRUE.equals(settled);
    }

    @Transactional(readOnly = true)
    public List<TierRow> tiers(LocalDate weekStart) {
        return jdbc.query("""
                SELECT c.tier, count(DISTINCT c.id) AS cohorts, count(m.user_id) AS members,
                       count(*) FILTER (WHERE m.outcome = 'PROMOTED') AS promoted,
                       count(*) FILTER (WHERE m.outcome = 'DEMOTED') AS demoted,
                       count(*) FILTER (WHERE m.outcome = 'STAY') AS kept
                FROM league_cohorts c LEFT JOIN league_members m ON m.cohort_id = c.id
                WHERE c.week_start = ? GROUP BY c.tier ORDER BY c.tier
                """, (rs, i) -> new TierRow(LeagueTier.of(rs.getInt("tier")), rs.getInt("cohorts"),
                rs.getInt("members"), rs.getInt("promoted"), rs.getInt("demoted"), rs.getInt("kept")),
                Date.valueOf(weekStart));
    }

    /** The number is the cohort's place among the tier's cohorts of that week; cohorts are only ever added, so it is stable. */
    @Transactional(readOnly = true)
    public CohortPageRows cohorts(LocalDate weekStart, LeagueTier tier, int limit, int offset) {
        long[] total = {0};
        List<CohortRow> rows = jdbc.query("""
                SELECT c.id, c.status, ROW_NUMBER() OVER (ORDER BY c.id) AS number, COUNT(*) OVER () AS total
                FROM league_cohorts c WHERE c.week_start = ? AND c.tier = ?
                ORDER BY c.id LIMIT ? OFFSET ?
                """, (rs, i) -> {
            total[0] = rs.getLong("total");
            return new CohortRow(rs.getLong("id"), rs.getInt("number"), "FINALIZED".equals(rs.getString("status")));
        }, Date.valueOf(weekStart), tier.level(), limit, offset);
        return new CohortPageRows(total[0], rows);
    }

    /** A settled member counts with the XP frozen at settlement, an unsettled one with XP earned so far. */
    @Transactional(readOnly = true)
    public Map<Long, CohortAggregate> aggregates(LocalDate weekStart, List<Long> cohortIds) {
        Map<Long, CohortAggregate> result = new HashMap<>();
        if (cohortIds.isEmpty()) {
            return result;
        }
        String placeholders = String.join(",", Collections.nCopies(cohortIds.size(), "?"));
        List<Object> args = new java.util.ArrayList<>();
        args.add(Date.valueOf(weekStart));
        args.add(Date.valueOf(weekStart.plusDays(6)));
        args.addAll(cohortIds);
        jdbc.query("""
                SELECT cohort_id, count(*) AS members, COALESCE(SUM(xp), 0) AS total_xp, COALESCE(MAX(xp), 0) AS top_xp,
                       count(*) FILTER (WHERE outcome = 'PROMOTED') AS promoted,
                       count(*) FILTER (WHERE outcome = 'DEMOTED') AS demoted
                FROM (SELECT m.cohort_id, m.outcome,
                             COALESCE(m.final_xp, (SELECT COALESCE(SUM(d.xp_earned), 0) FROM student_daily_activity d
                                                   WHERE d.student_id = m.user_id AND d.activity_date BETWEEN ? AND ?)) AS xp
                      FROM league_members m WHERE m.cohort_id IN (""" + placeholders + """
                )) t GROUP BY cohort_id
                """, rs -> {
            result.put(rs.getLong("cohort_id"), new CohortAggregate(rs.getInt("members"), rs.getLong("total_xp"),
                    rs.getLong("top_xp"), rs.getInt("promoted"), rs.getInt("demoted")));
        }, args.toArray());
        return result;
    }

    @Transactional(readOnly = true)
    public Optional<CohortInfo> cohort(long cohortId) {
        return jdbc.query("SELECT c.id, c.week_start, c.tier, c.status, " + COHORT_NUMBER
                        + " AS number FROM league_cohorts c WHERE c.id = ?",
                (rs, i) -> new CohortInfo(rs.getLong("id"), rs.getDate("week_start").toLocalDate(),
                        LeagueTier.of(rs.getInt("tier")), "FINALIZED".equals(rs.getString("status")), rs.getInt("number")),
                cohortId).stream().findFirst();
    }

    @Transactional(readOnly = true)
    public List<MemberRow> members(long cohortId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT m.user_id, u.full_name, u.email, u.avatar_url, COALESCE(SUM(d.xp_earned), 0) AS xp,
                       MAX(d.updated_at) FILTER (WHERE d.xp_earned > 0) AS last_scored_at,
                       m.final_rank, m.final_xp, m.outcome, u.is_active AND u.deleted_at IS NULL AS active,
                       u.leaderboard_visible AS visible,
                       EXISTS (SELECT 1 FROM leaderboard_exclusions e WHERE e.user_id = u.id) AS excluded
                FROM league_members m
                JOIN users u ON u.id = m.user_id
                LEFT JOIN student_daily_activity d
                       ON d.student_id = m.user_id AND d.activity_date BETWEEN ? AND ?
                WHERE m.cohort_id = ?
                GROUP BY m.cohort_id, m.user_id, u.id
                """, (rs, i) -> {
            Timestamp lastScored = rs.getTimestamp("last_scored_at");
            int finalRank = rs.getInt("final_rank");
            boolean noRank = rs.wasNull();
            long finalXp = rs.getLong("final_xp");
            boolean noFinalXp = rs.wasNull();
            return new MemberRow(rs.getLong("user_id"), rs.getString("full_name"), rs.getString("email"),
                    rs.getString("avatar_url"), rs.getLong("xp"), lastScored == null ? null : lastScored.toLocalDateTime(),
                    noRank ? null : finalRank, noFinalXp ? null : finalXp, rs.getString("outcome"),
                    rs.getBoolean("active"), rs.getBoolean("visible"), rs.getBoolean("excluded"));
        }, Date.valueOf(from), Date.valueOf(to), cohortId);
    }

    @Transactional(readOnly = true)
    public Optional<StudentRow> student(long userId) {
        return jdbc.query(STUDENT_SELECT + " WHERE u.id = ? AND u.role = 'STUDENT'", STUDENT_MAPPER, userId)
                .stream().findFirst();
    }

    /** Matches name or email; wildcard characters in the search are taken literally. */
    @Transactional(readOnly = true)
    public List<StudentHit> searchStudents(String search, LocalDate weekStart, int limit) {
        String like = "%" + AdminLeaderboardStore.escapeLike(search) + "%";
        return jdbc.query("""
                SELECT u.id, u.full_name, u.email, u.avatar_url, u.is_active AND u.deleted_at IS NULL AS active,
                       u.leaderboard_visible AS visible,
                       EXISTS (SELECT 1 FROM leaderboard_exclusions e WHERE e.user_id = u.id) AS excluded,
                       COALESCE(t.tier, 1) AS tier, c.id AS cohort_id, """ + COHORT_NUMBER + """
                       AS cohort_number
                FROM users u
                LEFT JOIN league_user_tiers t ON t.user_id = u.id
                LEFT JOIN league_members m ON m.user_id = u.id AND m.week_start = ?
                LEFT JOIN league_cohorts c ON c.id = m.cohort_id
                WHERE u.role = 'STUDENT' AND u.deleted_at IS NULL
                  AND (u.full_name ILIKE ? ESCAPE '\\' OR u.email ILIKE ? ESCAPE '\\')
                ORDER BY u.full_name, u.id LIMIT ?
                """, (rs, i) -> {
            long cohortId = rs.getLong("cohort_id");
            boolean noCohort = rs.wasNull();
            return new StudentHit(STUDENT_MAPPER.mapRow(rs, i), LeagueTier.of(rs.getInt("tier")),
                    noCohort ? null : cohortId, noCohort ? null : rs.getInt("cohort_number"));
        }, Date.valueOf(weekStart), like, like, limit);
    }

    @Transactional(readOnly = true)
    public List<HistoryRow> history(long userId, int limit) {
        return jdbc.query("""
                SELECT m.week_start, m.tier, c.id AS cohort_id, """ + COHORT_NUMBER + """
                       AS cohort_number, m.final_rank, m.final_xp, m.outcome
                FROM league_members m JOIN league_cohorts c ON c.id = m.cohort_id
                WHERE m.user_id = ? AND m.outcome IS NOT NULL
                ORDER BY m.week_start DESC LIMIT ?
                """, (rs, i) -> new HistoryRow(rs.getDate("week_start").toLocalDate(), LeagueTier.of(rs.getInt("tier")),
                rs.getLong("cohort_id"), rs.getInt("cohort_number"), rs.getInt("final_rank"), rs.getLong("final_xp"),
                rs.getString("outcome")), userId, limit);
    }

    private static final String STUDENT_SELECT = """
            SELECT u.id, u.full_name, u.email, u.avatar_url, u.is_active AND u.deleted_at IS NULL AS active,
                   u.leaderboard_visible AS visible,
                   EXISTS (SELECT 1 FROM leaderboard_exclusions e WHERE e.user_id = u.id) AS excluded
            FROM users u
            """;

    private static final org.springframework.jdbc.core.RowMapper<StudentRow> STUDENT_MAPPER = (rs, i) -> new StudentRow(
            rs.getLong("id"), rs.getString("full_name"), rs.getString("email"), rs.getString("avatar_url"),
            rs.getBoolean("active"), rs.getBoolean("visible"), rs.getBoolean("excluded"));
}
