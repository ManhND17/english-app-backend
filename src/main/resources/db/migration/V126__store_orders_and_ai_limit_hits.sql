-- One row per paid store order: a purchase, each renewal and each plan change. store_subscriptions is updated in
-- place on renewal, so without these rows neither renewals nor their revenue can be counted.
CREATE TABLE store_orders (
    id                    BIGSERIAL PRIMARY KEY,
    store_subscription_id BIGINT        NOT NULL REFERENCES store_subscriptions (id),
    user_id               BIGINT        NOT NULL REFERENCES users (id),
    plan_id               BIGINT        NOT NULL REFERENCES subscription_plans (id),
    order_id              VARCHAR(100)  NOT NULL,
    kind                  VARCHAR(20)   NOT NULL,
    -- The plan's price when the order was recorded: Google does not send the amount with the purchase.
    amount                DECIMAL(10, 2) NOT NULL,
    environment           VARCHAR(10)   NOT NULL,
    purchased_at          TIMESTAMP     NOT NULL,
    refunded_at           TIMESTAMP,
    CONSTRAINT uk_store_order UNIQUE (order_id)
);

CREATE INDEX idx_store_orders_purchased ON store_orders (purchased_at);
CREATE INDEX idx_store_orders_subscription ON store_orders (store_subscription_id);

-- Purchases made before this table: only their latest order is known, so each counts as one purchase.
INSERT INTO store_orders (store_subscription_id, user_id, plan_id, order_id, kind, amount, environment,
                          purchased_at, refunded_at)
SELECT s.id, s.user_id, s.plan_id, s.latest_order_id, 'NEW', p.price, s.environment,
       COALESCE(us.start_date, s.created_at),
       CASE WHEN s.state = 'REVOKED' THEN s.updated_at END
FROM store_subscriptions s
JOIN subscription_plans p ON p.id = s.plan_id
LEFT JOIN user_subscriptions us ON us.id = s.user_subscription_id
WHERE s.latest_order_id IS NOT NULL AND s.state <> 'PENDING'
ON CONFLICT (order_id) DO NOTHING;

-- Free learners refused by the daily AI limit, one row per learner and day: shows whether the limit is too tight.
CREATE TABLE ai_limit_hits (
    user_id BIGINT  NOT NULL REFERENCES users (id),
    day     DATE    NOT NULL,
    hits    INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, day)
);

CREATE INDEX idx_ai_limit_hits_day ON ai_limit_hits (day);
