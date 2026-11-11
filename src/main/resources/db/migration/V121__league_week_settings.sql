-- The league rules each week was played under. Created when the week starts from what admins saved at that moment, so
-- a later change applies from the next week and a settlement re-run for a past week reads the rules of that week.
CREATE TABLE league_week_settings (
    week_start        DATE      NOT NULL PRIMARY KEY,
    cohort_size       INTEGER   NOT NULL CHECK (cohort_size > 0),
    promote_count     INTEGER   NOT NULL CHECK (promote_count >= 0),
    demote_count      INTEGER   NOT NULL CHECK (demote_count >= 0),
    min_xp_to_promote INTEGER   NOT NULL CHECK (min_xp_to_promote >= 0),
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
