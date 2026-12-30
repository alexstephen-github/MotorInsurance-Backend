-- Motor Claims Portal schema

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ─── USER ───────────────────────────────────────────────────────────────────
CREATE TABLE "user" (
    id            UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(30)  NOT NULL CHECK (role IN ('POLICYHOLDER','CLAIMS_HANDLER','CLAIMS_ADJUSTER','CLAIMS_MANAGER')),
    display_name  VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_email UNIQUE (email)
);

-- ─── POLICY ─────────────────────────────────────────────────────────────────
CREATE TABLE policy (
    id                   UUID           NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    policy_number        VARCHAR(50)    NOT NULL,
    vehicle_registration VARCHAR(20)    NOT NULL,
    policyholder_name    VARCHAR(100)   NOT NULL,
    coverage_type        VARCHAR(50)    NOT NULL,
    coverage_limit       DECIMAL(12,2)  NOT NULL CHECK (coverage_limit > 0),
    deductible           DECIMAL(12,2)  NOT NULL CHECK (deductible >= 0),
    status               VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_policy_number UNIQUE (policy_number)
);

-- ─── CLAIM ──────────────────────────────────────────────────────────────────
CREATE TABLE claim (
    id                    UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_number          VARCHAR(20)  NOT NULL,
    policy_id             UUID         NOT NULL REFERENCES policy(id),
    policyholder_user_id  UUID         NOT NULL REFERENCES "user"(id),
    assigned_adjuster_id  UUID                  REFERENCES "user"(id),
    submitted_by_user_id  UUID         NOT NULL REFERENCES "user"(id),
    status                VARCHAR(35)  NOT NULL DEFAULT 'NEW_SUBMITTED'
        CHECK (status IN ('NEW_SUBMITTED','UNDER_REVIEW','ESCALATED','ASSESSED',
                          'PENDING_MANAGER_APPROVAL','APPROVED','REJECTED_BY_MANAGER','SETTLED','CLOSED')),
    incident_date         DATE         NOT NULL,
    incident_time         TIME         NOT NULL,
    incident_location     VARCHAR(255) NOT NULL,
    incident_description  TEXT         NOT NULL,
    weather_conditions    VARCHAR(100),
    road_conditions       VARCHAR(100),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_claim_number UNIQUE (claim_number)
);

CREATE INDEX idx_claim_policyholder ON claim(policyholder_user_id);
CREATE INDEX idx_claim_adjuster ON claim(assigned_adjuster_id);
CREATE INDEX idx_claim_status ON claim(status);

-- Auto-update updated_at
CREATE OR REPLACE FUNCTION update_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_claim_updated_at
    BEFORE UPDATE ON claim
    FOR EACH ROW EXECUTE FUNCTION update_updated_at();

-- ─── CLAIM_PARTIES ──────────────────────────────────────────────────────────
CREATE TABLE claim_parties (
    id                  UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id            UUID        NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    injuries_reported   BOOLEAN     NOT NULL DEFAULT FALSE,
    police_report_filed BOOLEAN     NOT NULL DEFAULT FALSE,
    police_report_number VARCHAR(50),
    other_driver_name   VARCHAR(100),
    other_vehicle_reg   VARCHAR(20),
    other_insurer       VARCHAR(100),
    CONSTRAINT uq_claim_parties UNIQUE (claim_id)
);

-- ─── EVIDENCE ───────────────────────────────────────────────────────────────
CREATE TABLE evidence (
    id           UUID          NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id     UUID          NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    file_name    VARCHAR(255)  NOT NULL,
    file_type    VARCHAR(50)   NOT NULL,
    file_size    BIGINT        NOT NULL CHECK (file_size > 0),
    storage_path VARCHAR(1000) NOT NULL,
    uploaded_at  TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_evidence_claim ON evidence(claim_id);

-- ─── ACTIVITY_EVENT ─────────────────────────────────────────────────────────
CREATE TABLE activity_event (
    id            UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    claim_id      UUID         NOT NULL REFERENCES claim(id) ON DELETE CASCADE,
    event_type    VARCHAR(50)  NOT NULL,
    actor_user_id UUID                  REFERENCES "user"(id),
    timestamp     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    details       TEXT
);

CREATE INDEX idx_activity_claim ON activity_event(claim_id, timestamp DESC);
