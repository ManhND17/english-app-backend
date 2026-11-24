-- Admin activation funnel: has this learner ever paid?
CREATE INDEX IF NOT EXISTS idx_store_orders_user ON store_orders (user_id);
