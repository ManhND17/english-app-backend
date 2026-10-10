-- Per-plan limits for learner-created speaking scenarios.
ALTER TABLE subscription_plans
    ADD COLUMN custom_scenario_limit     INT,
    ADD COLUMN custom_session_turn_limit INT;

UPDATE subscription_plans SET custom_scenario_limit = 3,  custom_session_turn_limit = 10 WHERE name = 'BASIC';
UPDATE subscription_plans SET custom_scenario_limit = 20, custom_session_turn_limit = 20 WHERE name = 'PREMIUM';
