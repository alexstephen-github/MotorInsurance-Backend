-- Sprint 3: Payment Processing, Claim Closure, and Reporting

-- ─── Add closedAt to claim for KPI cycle-time calculation ────────────────────
ALTER TABLE claim ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ;

-- ─── Add settlement breakdown fields for manager approval queue (US-06-004) ──
ALTER TABLE settlement
    ADD COLUMN IF NOT EXISTS repair_cost_estimate   DECIMAL(12,2),
    ADD COLUMN IF NOT EXISTS deductible_applied     DECIMAL(12,2),
    ADD COLUMN IF NOT EXISTS depreciation_adjustment DECIMAL(12,2),
    ADD COLUMN IF NOT EXISTS coverage_cap_applied   BOOLEAN NOT NULL DEFAULT FALSE;

-- ─── PAYMENT (US-07-001) ─────────────────────────────────────────────────────
CREATE TABLE payment (
    id                       UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id                 UUID          NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    payment_reference        VARCHAR(100)  NOT NULL,
    payment_amount           DECIMAL(12,2) NOT NULL CHECK (payment_amount > 0),
    payment_date             DATE          NOT NULL,
    processed_by_adjuster_id UUID          NOT NULL REFERENCES "user"(id),
    processed_at             TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payment_claim UNIQUE (claim_id)
);

CREATE INDEX idx_payment_claim ON payment(claim_id);
