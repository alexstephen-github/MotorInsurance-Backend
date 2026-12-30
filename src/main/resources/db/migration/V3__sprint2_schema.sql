-- Sprint 2: Adjuster Workbench and Settlement Management

-- ─── Add vehicleYear to policy ───────────────────────────────────────────────
ALTER TABLE policy ADD COLUMN IF NOT EXISTS vehicle_year INT;

-- ─── DAMAGE_ASSESSMENT ───────────────────────────────────────────────────────
CREATE TABLE damage_assessment (
    id                   UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id             UUID          NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    damage_areas         TEXT          NOT NULL DEFAULT '[]',
    severity             VARCHAR(15)   NOT NULL
        CHECK (severity IN ('MINOR','MODERATE','SEVERE','TOTAL_LOSS')),
    assessment_notes     TEXT,
    repair_cost_estimate DECIMAL(12,2) CHECK (repair_cost_estimate >= 0),
    saved_at             TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    saved_by_adjuster_id UUID          NOT NULL REFERENCES "user"(id),
    CONSTRAINT uq_damage_assessment_claim UNIQUE (claim_id)
);

CREATE INDEX idx_damage_assessment_claim ON damage_assessment(claim_id);

-- ─── FRAUD_FLAG ──────────────────────────────────────────────────────────────
CREATE TABLE fraud_flag (
    id               UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id         UUID         NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    rule_code        VARCHAR(50)  NOT NULL,
    rule_description TEXT         NOT NULL,
    triggered_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_fraud_flag_claim ON fraud_flag(claim_id);

-- ─── SETTLEMENT ──────────────────────────────────────────────────────────────
CREATE TABLE settlement (
    id                       UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id                 UUID          NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    recommended_payout       DECIMAL(12,2) NOT NULL,
    override_amount          DECIMAL(12,2),
    override_justification   TEXT,
    final_payout             DECIMAL(12,2) NOT NULL,
    submitted_by_adjuster_id UUID          NOT NULL REFERENCES "user"(id),
    submitted_at             TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    approval_status          VARCHAR(25)   NOT NULL DEFAULT 'PENDING'
        CHECK (approval_status IN ('PENDING','AUTO_APPROVED','APPROVED','REJECTED')),
    manager_decision         VARCHAR(20),
    rejection_reason         TEXT,
    decided_at               TIMESTAMPTZ,
    decided_by_manager_id    UUID          REFERENCES "user"(id)
);

CREATE INDEX idx_settlement_claim ON settlement(claim_id);
CREATE INDEX idx_settlement_status ON settlement(approval_status);
