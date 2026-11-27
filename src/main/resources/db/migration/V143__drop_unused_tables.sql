-- Each table has no reader or writer left in the code (daily_goals and xp_transactions never had a reader,
-- minigame_results was replaced by minigame_rounds in V55) and nothing references them.
DROP TABLE IF EXISTS minigame_results;
DROP TABLE IF EXISTS daily_goals;
DROP TABLE IF EXISTS xp_transactions;
