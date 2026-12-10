-- V159 copied Google Play identifiers. App Store Connect uses promax instead.
-- Preserve explicitly customized Apple identifiers and all Google identifiers.
UPDATE subscription_plans
SET apple_product_id = 'promax'
WHERE name = 'PRO_MAX'
  AND apple_product_id = 'pro_max';
