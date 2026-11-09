package com.example.english_app.repository.leaderboard;

/** SQL shared by every query that ranks students, so the eligibility rules live in one place. */
public final class LeaderboardSql {

    private LeaderboardSql() {
    }

    /**
     * Ranks eligible students for :metric over [:from, :to]. Eligible: active, not deleted, visible and not excluded.
     * {@code rnk} is the shared rank (1, 2, 2, 4); {@code pos} is a unique order where whoever scored first wins a tie.
     * Expects :metric ('XP' or 'STUDY_TIME'), :from and :to.
     */
    public static final String RANKED_CTE = """
            WITH scores AS (
                SELECT d.student_id AS student_id,
                       CASE WHEN CAST(:metric AS text) = 'XP' THEN SUM(d.xp_earned)
                            ELSE SUM(d.measured_seconds + d.estimated_seconds) / 60 END AS score,
                       MAX(d.updated_at) AS last_scored_at
                FROM student_daily_activity d
                JOIN users u ON u.id = d.student_id
                WHERE d.activity_date BETWEEN :from AND :to
                  AND u.role = 'STUDENT' AND u.is_active = TRUE AND u.deleted_at IS NULL
                  AND u.leaderboard_visible = TRUE
                  AND NOT EXISTS (SELECT 1 FROM leaderboard_exclusions e WHERE e.user_id = u.id)
                GROUP BY d.student_id
            ), ranked AS (
                SELECT student_id, score,
                       RANK() OVER (ORDER BY score DESC) AS rnk,
                       ROW_NUMBER() OVER (ORDER BY score DESC, last_scored_at ASC, student_id ASC) AS pos,
                       COUNT(*) OVER () AS total
                FROM scores
                WHERE score > 0
            )
            """;
}
