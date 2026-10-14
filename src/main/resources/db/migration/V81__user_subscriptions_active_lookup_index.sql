-- Course access reads the student's current plan on every class request (PlanAccessService.currentPlan).
CREATE INDEX IF NOT EXISTS idx_user_subscriptions_user_status_end
    ON user_subscriptions (user_id, status, end_date);
