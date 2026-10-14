-- PRO MAX plan (PREMIUM + teacher support) and Google Play subscriptions.
-- Numbered V79 because V78 is reserved for learner milestones (Module 5 F7); out-of-order is enabled.

ALTER TABLE subscription_plans
    ADD COLUMN google_product_id VARCHAR(100);

ALTER TABLE subscription_plans
    ADD CONSTRAINT uk_subscription_plans_google_product UNIQUE (google_product_id);

INSERT INTO subscription_plans (name, price, duration_days, ai_prompt_limit, custom_scenario_limit,
                                custom_session_turn_limit, description)
VALUES ('PRO_MAX', 1000.00, 30, NULL, 20, 20,
        'Toàn bộ quyền lợi Premium, cộng giáo viên theo dõi tiến độ, giao bài và nhận xét.')
ON CONFLICT (name) DO NOTHING;

UPDATE subscription_plans SET price = 500.00 WHERE name = 'PREMIUM';
UPDATE subscription_plans SET price = 1000.00 WHERE name = 'PRO_MAX';

UPDATE subscription_plans SET google_product_id = 'premium' WHERE name = 'PREMIUM';
UPDATE subscription_plans SET google_product_id = 'pro_max' WHERE name = 'PRO_MAX';

-- One row per store purchase token. user_subscriptions keeps being the entitlement source (AiPlanLimits);
-- each store subscription owns one user_subscriptions row that is updated in place on every renewal.
CREATE TABLE store_subscriptions (
    id                   BIGSERIAL PRIMARY KEY,
    user_id              BIGINT       NOT NULL REFERENCES users (id),
    plan_id              BIGINT       NOT NULL REFERENCES subscription_plans (id),
    user_subscription_id BIGINT       REFERENCES user_subscriptions (id),
    store                VARCHAR(10)  NOT NULL,
    product_id           VARCHAR(100) NOT NULL,
    -- Google: purchaseToken. A new token is issued on upgrade/downgrade; the old one is marked REPLACED.
    store_reference      VARCHAR(500) NOT NULL,
    latest_order_id      VARCHAR(100),
    state                VARCHAR(30)  NOT NULL,
    auto_renewing        BOOLEAN      NOT NULL DEFAULT TRUE,
    expires_at           TIMESTAMP,
    environment          VARCHAR(10)  NOT NULL,
    acknowledged         BOOLEAN      NOT NULL DEFAULT FALSE,
    raw_payload          JSONB,
    created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_store_subscription UNIQUE (store, store_reference)
);

CREATE INDEX idx_store_subscriptions_user ON store_subscriptions (user_id);
CREATE INDEX idx_store_subscriptions_state_expiry ON store_subscriptions (state, expires_at);

-- Processed store notifications, so a redelivered Pub/Sub message is applied once.
CREATE TABLE store_notifications (
    id          BIGSERIAL PRIMARY KEY,
    store       VARCHAR(10)  NOT NULL,
    message_id  VARCHAR(200) NOT NULL,
    received_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_store_notification UNIQUE (store, message_id)
);
