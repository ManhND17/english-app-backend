-- App Store subscription products, sold alongside Google Play. store_subscriptions already carries store = 'APPLE'.
ALTER TABLE subscription_plans
    ADD COLUMN apple_product_id VARCHAR(100);

ALTER TABLE subscription_plans
    ADD CONSTRAINT uk_subscription_plans_apple_product UNIQUE (apple_product_id);

-- Same ids as Google Play so one App Store Connect setup matches; admins can change them per plan.
UPDATE subscription_plans SET apple_product_id = google_product_id WHERE google_product_id IS NOT NULL;
