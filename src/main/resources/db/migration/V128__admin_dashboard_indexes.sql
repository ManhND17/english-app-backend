-- Admin dashboard time series: sign-ups per day and refunds per day.
CREATE INDEX IF NOT EXISTS idx_users_created_at ON users (created_at);
CREATE INDEX IF NOT EXISTS idx_store_orders_refunded ON store_orders (refunded_at) WHERE refunded_at IS NOT NULL;
