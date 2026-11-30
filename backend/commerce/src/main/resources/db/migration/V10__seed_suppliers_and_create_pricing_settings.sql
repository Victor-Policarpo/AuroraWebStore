INSERT INTO suppliers (id, name, code, active, created_at, updated_at)
SELECT gen_random_uuid(), seed.name, seed.code, TRUE, NOW(), NOW()
FROM (VALUES ('Mock Supplier A', 'MOCK_A'), ('Mock Supplier B', 'MOCK_B')) AS seed(name, code)
WHERE NOT EXISTS (SELECT 1 FROM suppliers s WHERE s.name = seed.name AND s.code <> seed.code)
ON CONFLICT (code) DO UPDATE SET active = TRUE, updated_at = NOW();

ALTER TABLE supplier_offers
    ADD COLUMN platform VARCHAR(100),
    ADD COLUMN region VARCHAR(100);

CREATE TABLE pricing_settings (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    margin NUMERIC(10, 8) NOT NULL CHECK (margin >= 0 AND margin < 1),
    updated_at TIMESTAMPTZ NOT NULL
);

INSERT INTO pricing_settings (id, margin, updated_at) VALUES (1, 0.10000000, NOW());
