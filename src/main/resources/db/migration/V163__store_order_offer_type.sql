-- Track whether a store order used a promo code, free trial, or discount offer, and fix prior promo rows.
ALTER TABLE store_orders
    ADD COLUMN IF NOT EXISTS offer_type VARCHAR(20) NOT NULL DEFAULT 'REGULAR';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_store_orders_offer_type'
    ) THEN
        ALTER TABLE store_orders
            ADD CONSTRAINT chk_store_orders_offer_type
            CHECK (offer_type IN ('REGULAR', 'PROMO_CODE', 'FREE_TRIAL', 'DISCOUNT_OFFER'));
    END IF;
END $$;

-- Backfill initial Google Play promo-code and free-trial orders already saved at full list price.
UPDATE store_orders o
SET offer_type = CASE
        WHEN COALESCE(jsonb_typeof(ss.raw_payload -> 'lineItems' -> 0 -> 'signupPromotion'), '') = 'object'
             AND ss.raw_payload -> 'lineItems' -> 0 -> 'signupPromotion' <> '{}'::jsonb
            THEN 'PROMO_CODE'
        ELSE 'FREE_TRIAL'
    END,
    amount = 0.00
FROM store_subscriptions ss
WHERE o.store_subscription_id = ss.id
  AND ss.store = 'GOOGLE'
  AND o.order_id NOT LIKE '%..%'
  AND o.offer_type = 'REGULAR'
  AND (
      (COALESCE(jsonb_typeof(ss.raw_payload -> 'lineItems' -> 0 -> 'signupPromotion'), '') = 'object'
       AND ss.raw_payload -> 'lineItems' -> 0 -> 'signupPromotion' <> '{}'::jsonb)
      OR (ss.raw_payload -> 'lineItems' -> 0 -> 'offerPhase') ? 'freeTrial'
  );
