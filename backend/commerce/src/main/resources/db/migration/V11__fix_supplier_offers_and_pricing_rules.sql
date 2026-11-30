-- V11__fix_supplier_offers_and_pricing_rules.sql
--
-- Fixes the QA audit findings around supplier offers, mock seeds and pricing:
--   A1 - backfill and enforce platform/region on existing supplier offers;
--   M1 - idempotent MOCK_A/MOCK_B seed based only on the supplier code;
--   A5 - offers are unique per product/supplier/platform/region/currency;
--   M2/M10 - optimistic locking and idempotent pricing settings bootstrap.

-- ---------------------------------------------------------------------------
-- A1. Backfill platform/region from the associated product, or legacy defaults.
-- ---------------------------------------------------------------------------
UPDATE supplier_offers offer
SET platform = COALESCE(NULLIF(BTRIM(offer.platform), ''), NULLIF(BTRIM(product.platform), ''), 'STEAM'),
    region = COALESCE(NULLIF(BTRIM(offer.region), ''), NULLIF(BTRIM(product.region), ''), 'BR')
FROM products product
WHERE offer.product_id = product.id
  AND (offer.platform IS NULL OR BTRIM(offer.platform) = ''
       OR offer.region IS NULL OR BTRIM(offer.region) = '');

-- Canonical vocabulary: uppercase + trim. "PC" is treated as the same
-- commercial platform as "STEAM" for eligibility matching.
UPDATE supplier_offers
SET platform = UPPER(BTRIM(platform))
WHERE platform IS NOT NULL AND BTRIM(platform) <> '';

UPDATE supplier_offers
SET region = UPPER(BTRIM(region))
WHERE region IS NOT NULL AND BTRIM(region) <> '';

UPDATE supplier_offers
SET platform = 'STEAM'
WHERE platform = 'PC';

UPDATE supplier_offers
SET platform = 'STEAM'
WHERE platform IS NULL OR BTRIM(platform) = '';

UPDATE supplier_offers
SET region = 'BR'
WHERE region IS NULL OR BTRIM(region) = '';

ALTER TABLE supplier_offers
    ALTER COLUMN platform SET NOT NULL,
    ALTER COLUMN region SET NOT NULL;

-- ---------------------------------------------------------------------------
-- M1. Ensure the mock suppliers exist. The previous seed skipped the insert
-- whenever a supplier with a similar name but another code existed. Here the
-- conflict target is exclusively the supplier code, as required.
-- ---------------------------------------------------------------------------
INSERT INTO suppliers (id, name, code, active, created_at, updated_at)
SELECT gen_random_uuid(),
       CASE
           WHEN EXISTS (
               SELECT 1 FROM suppliers conflicting_name
               WHERE conflicting_name.name = seed.name
                 AND conflicting_name.code <> seed.code
           )
               THEN seed.name || ' (' || seed.code || ')'
           ELSE seed.name
       END,
       seed.code,
       TRUE,
       NOW(),
       NOW()
FROM (VALUES ('Mock Supplier A', 'MOCK_A'), ('Mock Supplier B', 'MOCK_B')) AS seed(name, code)
WHERE NOT EXISTS (SELECT 1 FROM suppliers existing WHERE existing.code = seed.code)
ON CONFLICT (code) DO UPDATE
    SET active = TRUE,
        updated_at = NOW();

-- ---------------------------------------------------------------------------
-- A5. An offer is now identified by product + supplier + platform + region +
-- currency, allowing the same supplier to sell several regional/platform
-- variants of the same product.
-- ---------------------------------------------------------------------------
ALTER TABLE supplier_offers
    DROP CONSTRAINT IF EXISTS uq_supplier_offers_product_supplier;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'uq_supplier_offers_identity'
          AND conrelid = 'supplier_offers'::regclass
    ) THEN
        ALTER TABLE supplier_offers
            ADD CONSTRAINT uq_supplier_offers_identity
                UNIQUE (product_id, supplier_id, platform, region, wholesale_currency);
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- M2/M10. Optimistic locking for entities mutated by concurrent syncs and
-- pricing updates.
-- ---------------------------------------------------------------------------
ALTER TABLE products
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE supplier_offers
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE pricing_settings
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- Idempotent bootstrap of the single global pricing settings row (B9/M5).
INSERT INTO pricing_settings (id, margin, updated_at, version)
VALUES (1, 0.10000000, NOW(), 0)
ON CONFLICT (id) DO NOTHING;
