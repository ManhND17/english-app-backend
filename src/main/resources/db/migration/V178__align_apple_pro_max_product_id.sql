-- App Store Connect uses pro_max, matching the Google Play product identifier.
-- Correct the legacy mapping from V169 without replacing custom product identifiers.
UPDATE subscription_plans
SET apple_product_id = 'pro_max'
WHERE name = 'PRO_MAX'
  AND apple_product_id = 'promax';
