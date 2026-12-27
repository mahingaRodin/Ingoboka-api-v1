CREATE TABLE platform_complaints (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES users(id),
    category VARCHAR(32) NOT NULL,
    related_reference VARCHAR(100),
    description VARCHAR(2000) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN','IN_REVIEW','AWAITING_CUSTOMER','ESCALATED','RESOLVED','CLOSED')),
    assigned_to UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX platform_complaints_owner ON platform_complaints(owner_id, updated_at);
CREATE TABLE complaint_updates (
    id BIGSERIAL PRIMARY KEY,
    complaint_id UUID NOT NULL REFERENCES platform_complaints(id),
    actor UUID NOT NULL REFERENCES users(id),
    status VARCHAR(24) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX complaint_updates_ticket ON complaint_updates(complaint_id, id);
