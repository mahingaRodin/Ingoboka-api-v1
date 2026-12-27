ALTER TABLE policy_applications
    ADD COLUMN consent_language VARCHAR(2) CHECK (consent_language IN ('rw','en')),
    ADD COLUMN consent_channel VARCHAR(12),
    ADD COLUMN acknowledged_version VARCHAR(32),
    ADD COLUMN consent_actor UUID REFERENCES users(id);
CREATE INDEX idx_application_agent ON policy_applications(organization_id, consent_actor, submitted_at);
ALTER TABLE policies ADD COLUMN demo BOOLEAN NOT NULL DEFAULT FALSE;
