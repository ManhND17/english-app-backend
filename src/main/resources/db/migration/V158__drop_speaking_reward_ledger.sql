-- The ledger only guarded "XP once per session". reportDone already locks the session row and stops when the
-- session is COMPLETED, a status nothing reopens, so the grant runs once without it.
DROP TABLE IF EXISTS speaking_reward_ledger;
