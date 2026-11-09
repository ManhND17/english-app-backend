package com.example.english_app.repository.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.service.league.LeagueSettlement.Outcome;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class LeagueStore {

    private static final int BATCH_SIZE = 1000;

    /**
     * Same eligibility as the global leaderboard: active, visible, not excluded. Starts with a space on purpose: a
     * text block strips trailing blanks, so a preceding "AND " would otherwise run into the first condition.
     */
    private static final String ELIGIBLE_USER = " " + """
            u.role = 'STUDENT' AND u.is_active = TRUE AND u.deleted_at IS NULL AND u.leaderboard_visible = TRUE
            AND NOT EXISTS (SELECT 1 FROM leaderboard_exclusions e WHERE e.user_id = u.id)
            """;

    public record CohortRef(long id, LocalDate weekStart, LeagueTier tier) {
    }

    /** A cohort member with the XP earned in the queried date range. */
    public record RankedMember(long userId, String fullName, String avatarUrl, long xp) {
    }

    public record Placement(long userId, LeagueTier tier) {
    }

    public record PastResult(LocalDate weekStart, LeagueTier tier, int rank, long xp, String outcome) {
    }

    public record TierCount(LeagueTier tier, int cohorts, int members) {
    }

    public record ResultRecipient(long userId, String locale, LeagueTier tier, int rank, long xp, String outcome) {
    }

    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<CohortRef> activeCohortsBefore(LocalDate weekStart) {
        return jdbc.query("SELECT id, week_start, tier FROM league_cohorts WHERE status = 'ACTIVE' AND week_start < ? "
                        + "ORDER BY week_start, id",
                (rs, i) -> new CohortRef(rs.getLong("id"), rs.getDate("week_start").toLocalDate(),
                        LeagueTier.of(rs.getInt("tier"))), Date.valueOf(weekStart));
    }

    /**
     * Eligible members of the cohort, best first: more XP, then whoever reached it earlier, then lower id.
     * Members with no XP are included (last), so a cohort always shows everyone who is in it.
     */
    @Transactional(readOnly = true)
    public List<RankedMember> rankedMembers(long cohortId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT m.user_id, u.full_name, u.avatar_url, COALESCE(SUM(d.xp_earned), 0) AS xp,
                       MAX(d.updated_at) FILTER (WHERE d.xp_earned > 0) AS last_scored_at
                FROM league_members m
                JOIN users u ON u.id = m.user_id
                LEFT JOIN student_daily_activity d
                       ON d.student_id = m.user_id AND d.activity_date BETWEEN ? AND ?
                WHERE m.cohort_id = ? AND """ + ELIGIBLE_USER + """
                GROUP BY m.user_id, u.full_name, u.avatar_url
                ORDER BY xp DESC, last_scored_at ASC NULLS LAST, m.user_id ASC
                """, (rs, i) -> new RankedMember(rs.getLong("user_id"), rs.getString("full_name"),
                rs.getString("avatar_url"), rs.getLong("xp")), Date.valueOf(from), Date.valueOf(to), cohortId);
    }

    /**
     * Settles one cohort: freezes rank, XP and outcome on each member and moves their tier. Returns false, changing
     * nothing, when another run already settled it.
     */
    @Transactional
    public boolean finalizeCohort(long cohortId, List<Outcome> outcomes) {
        int claimed = jdbc.update("UPDATE league_cohorts SET status = 'FINALIZED' WHERE id = ? AND status = 'ACTIVE'", cohortId);
        if (claimed == 0) {
            return false;
        }
        jdbc.batchUpdate("""
                UPDATE league_members SET final_rank = ?, final_xp = ?, outcome = ? WHERE cohort_id = ? AND user_id = ?
                """, outcomes, BATCH_SIZE, (ps, outcome) -> {
            ps.setInt(1, outcome.rank());
            ps.setLong(2, outcome.xp());
            ps.setString(3, outcome.result().name());
            ps.setLong(4, cohortId);
            ps.setLong(5, outcome.userId());
        });
        jdbc.batchUpdate("""
                INSERT INTO league_user_tiers (user_id, tier) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET tier = EXCLUDED.tier, updated_at = CURRENT_TIMESTAMP
                """, outcomes, BATCH_SIZE, (ps, outcome) -> {
            ps.setLong(1, outcome.userId());
            ps.setInt(2, outcome.newTier().level());
        });
        return true;
    }

    /** Students who finished the week with XP and a settled outcome, with the tier they now play in. */
    @Transactional(readOnly = true)
    public List<Placement> participantsOf(LocalDate weekStart) {
        return jdbc.query("""
                SELECT m.user_id, t.tier
                FROM league_members m
                JOIN league_user_tiers t ON t.user_id = m.user_id
                JOIN users u ON u.id = m.user_id
                WHERE m.week_start = ? AND m.outcome IS NOT NULL AND m.final_xp > 0 AND """ + ELIGIBLE_USER,
                (rs, i) -> new Placement(rs.getLong("user_id"), LeagueTier.of(rs.getInt("tier"))), Date.valueOf(weekStart));
    }

    @Transactional(readOnly = true)
    public Set<Long> memberIds(LocalDate weekStart) {
        return new HashSet<>(jdbc.queryForList("SELECT user_id FROM league_members WHERE week_start = ?", Long.class,
                Date.valueOf(weekStart)));
    }

    @Transactional(readOnly = true)
    public int cohortCount(LocalDate weekStart) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM league_cohorts WHERE week_start = ?", Integer.class,
                Date.valueOf(weekStart));
        return count == null ? 0 : count;
    }

    @Transactional
    public void createCohort(LocalDate weekStart, LeagueTier tier, List<Long> userIds) {
        Long cohortId = jdbc.queryForObject(
                "INSERT INTO league_cohorts (week_start, tier) VALUES (?, ?) RETURNING id", Long.class,
                Date.valueOf(weekStart), tier.level());
        jdbc.batchUpdate("""
                INSERT INTO league_members (cohort_id, user_id, week_start, tier) VALUES (?, ?, ?, ?)
                ON CONFLICT (week_start, user_id) DO NOTHING
                """, userIds, BATCH_SIZE, (ps, userId) -> {
            ps.setLong(1, cohortId);
            ps.setLong(2, userId);
            ps.setDate(3, Date.valueOf(weekStart));
            ps.setInt(4, tier.level());
        });
    }

    /** Eligible students with XP in the range who are not in any cohort of that week yet. */
    @Transactional(readOnly = true)
    public List<Long> unplacedWithXp(LocalDate weekStart, LocalDate from, LocalDate to) {
        return jdbc.queryForList("""
                SELECT d.student_id
                FROM student_daily_activity d
                JOIN users u ON u.id = d.student_id
                WHERE d.activity_date BETWEEN ? AND ? AND """ + ELIGIBLE_USER + """
                  AND NOT EXISTS (SELECT 1 FROM league_members m WHERE m.user_id = d.student_id AND m.week_start = ?)
                GROUP BY d.student_id
                HAVING SUM(d.xp_earned) > 0
                """, Long.class, Date.valueOf(from), Date.valueOf(to), Date.valueOf(weekStart));
    }

    @Transactional(readOnly = true)
    public Map<Long, LeagueTier> tiersOf(List<Long> userIds) {
        Map<Long, LeagueTier> tiers = new HashMap<>();
        for (int from = 0; from < userIds.size(); from += BATCH_SIZE) {
            List<Long> chunk = userIds.subList(from, Math.min(from + BATCH_SIZE, userIds.size()));
            String placeholders = String.join(",", java.util.Collections.nCopies(chunk.size(), "?"));
            jdbc.query("SELECT user_id, tier FROM league_user_tiers WHERE user_id IN (" + placeholders + ")",
                    rs -> {
                        tiers.put(rs.getLong("user_id"), LeagueTier.of(rs.getInt("tier")));
                    }, chunk.toArray());
        }
        return tiers;
    }

    @Transactional(readOnly = true)
    public LeagueTier tierOf(long userId) {
        return tiersOf(List.of(userId)).getOrDefault(userId, LeagueTier.BRONZE);
    }

    @Transactional(readOnly = true)
    public Optional<CohortRef> cohortOf(long userId, LocalDate weekStart) {
        return jdbc.query("""
                SELECT c.id, c.week_start, c.tier FROM league_members m JOIN league_cohorts c ON c.id = m.cohort_id
                WHERE m.user_id = ? AND m.week_start = ?
                """, (rs, i) -> new CohortRef(rs.getLong("id"), rs.getDate("week_start").toLocalDate(),
                LeagueTier.of(rs.getInt("tier"))), userId, Date.valueOf(weekStart)).stream().findFirst();
    }

    /**
     * Puts a student who started earning XP mid-week into the least full cohort of their tier (or a new one).
     * The advisory lock serialises placements for the same week and tier, so two requests cannot both fill the last
     * seat or create duplicate cohorts. Idempotent: an already placed student keeps their cohort.
     */
    @Transactional
    public CohortRef placeLateJoiner(long userId, LocalDate weekStart, LeagueTier tier, int maxSize) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(?)", weekStart.toEpochDay() * 10 + tier.level());
        Optional<CohortRef> existing = cohortOf(userId, weekStart);
        if (existing.isPresent()) {
            return existing.get();
        }
        List<Long> open = jdbc.queryForList("""
                SELECT c.id FROM league_cohorts c
                WHERE c.week_start = ? AND c.tier = ? AND c.status = 'ACTIVE'
                  AND (SELECT count(*) FROM league_members m WHERE m.cohort_id = c.id) < ?
                ORDER BY (SELECT count(*) FROM league_members m WHERE m.cohort_id = c.id), c.id LIMIT 1
                """, Long.class, Date.valueOf(weekStart), tier.level(), maxSize);
        long cohortId = open.isEmpty()
                ? jdbc.queryForObject("INSERT INTO league_cohorts (week_start, tier) VALUES (?, ?) RETURNING id",
                Long.class, Date.valueOf(weekStart), tier.level())
                : open.getFirst();
        jdbc.update("INSERT INTO league_members (cohort_id, user_id, week_start, tier) VALUES (?, ?, ?, ?) "
                + "ON CONFLICT (week_start, user_id) DO NOTHING", cohortId, userId, Date.valueOf(weekStart), tier.level());
        return new CohortRef(cohortId, weekStart, tier);
    }

    @Transactional(readOnly = true)
    public long weekXp(long userId, LocalDate from, LocalDate to) {
        Long xp = jdbc.queryForObject("""
                SELECT COALESCE(SUM(xp_earned), 0) FROM student_daily_activity
                WHERE student_id = ? AND activity_date BETWEEN ? AND ?
                """, Long.class, userId, Date.valueOf(from), Date.valueOf(to));
        return xp == null ? 0 : xp;
    }

    @Transactional(readOnly = true)
    public Optional<PastResult> lastResult(long userId, LocalDate before) {
        return jdbc.query("""
                SELECT week_start, tier, final_rank, final_xp, outcome FROM league_members
                WHERE user_id = ? AND outcome IS NOT NULL AND week_start < ?
                ORDER BY week_start DESC LIMIT 1
                """, (rs, i) -> new PastResult(rs.getDate("week_start").toLocalDate(), LeagueTier.of(rs.getInt("tier")),
                rs.getInt("final_rank"), rs.getLong("final_xp"), rs.getString("outcome")),
                userId, Date.valueOf(before)).stream().findFirst();
    }

    /** Settled results of a week for everyone who can still be told about them. */
    @Transactional(readOnly = true)
    public List<ResultRecipient> resultRecipients(LocalDate weekStart) {
        return jdbc.query("""
                SELECT m.user_id, u.locale, m.tier, m.final_rank, m.final_xp, m.outcome
                FROM league_members m JOIN users u ON u.id = m.user_id
                WHERE m.week_start = ? AND m.outcome IS NOT NULL AND m.final_xp > 0
                  AND u.leaderboard_notifications = TRUE AND """ + ELIGIBLE_USER,
                (rs, i) -> new ResultRecipient(rs.getLong("user_id"), rs.getString("locale"),
                        LeagueTier.of(rs.getInt("tier")), rs.getInt("final_rank"), rs.getLong("final_xp"),
                        rs.getString("outcome")), Date.valueOf(weekStart));
    }

    @Transactional(readOnly = true)
    public List<TierCount> overview(LocalDate weekStart) {
        return jdbc.query("""
                SELECT c.tier, count(DISTINCT c.id) AS cohorts, count(m.user_id) AS members
                FROM league_cohorts c LEFT JOIN league_members m ON m.cohort_id = c.id
                WHERE c.week_start = ? GROUP BY c.tier ORDER BY c.tier
                """, (rs, i) -> new TierCount(LeagueTier.of(rs.getInt("tier")), rs.getInt("cohorts"), rs.getInt("members")),
                Date.valueOf(weekStart));
    }
}
