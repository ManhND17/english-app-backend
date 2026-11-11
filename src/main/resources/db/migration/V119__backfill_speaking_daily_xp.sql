-- Speaking XP was added to student_stats.total_xp but never to student_daily_activity.xp_earned, so weekly
-- leaderboards and leagues (SUM over xp_earned) missed it. Only rewards since daily XP started being recorded (V118)
-- are restored: earlier XP of every source has no per-day figure, so adding speaking alone would skew those days.
-- total_xp already includes these rewards and is left untouched.
INSERT INTO student_daily_activity (
    student_id, activity_date, measured_seconds, estimated_seconds, activity_count, xp_earned, updated_at)
SELECT r.student_id, CAST(r.created_at AS DATE), 0, 0, 0, SUM(r.xp_amount), CURRENT_TIMESTAMP
FROM speaking_reward_ledger r
WHERE r.xp_amount > 0
  AND r.created_at >= COALESCE(
        (SELECT MIN(h.installed_on) FROM flyway_schema_history h WHERE h.version = '118'),
        TIMESTAMP '9999-12-31')
GROUP BY r.student_id, CAST(r.created_at AS DATE)
ON CONFLICT (student_id, activity_date)
DO UPDATE SET
    xp_earned = student_daily_activity.xp_earned + EXCLUDED.xp_earned,
    updated_at = EXCLUDED.updated_at;
