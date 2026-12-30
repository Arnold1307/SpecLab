CREATE TABLE spec_ticket_breakdown_preview (
    preview_id UUID PRIMARY KEY,
    spec_version_id UUID NOT NULL REFERENCES spec_version(id),
    requested_by VARCHAR(120) NOT NULL,
    model_provider VARCHAR(80),
    model_name VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE spec_ticket_breakdown_item (
    preview_id UUID NOT NULL REFERENCES spec_ticket_breakdown_preview(preview_id) ON DELETE CASCADE,
    client_id VARCHAR(40) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    issue_type VARCHAR(80) NOT NULL,
    priority VARCHAR(40) NOT NULL,
    requirement_ids TEXT NOT NULL,
    scenario_ids TEXT NOT NULL,
    blocked_by TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ticket_key VARCHAR(80),
    error TEXT,
    PRIMARY KEY (preview_id, client_id)
);

CREATE TABLE spec_ticket_breakdown_link (
    preview_id UUID NOT NULL REFERENCES spec_ticket_breakdown_preview(preview_id) ON DELETE CASCADE,
    client_id VARCHAR(40) NOT NULL,
    blocked_by_client_id VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    PRIMARY KEY (preview_id, client_id, blocked_by_client_id),
    FOREIGN KEY (preview_id, client_id) REFERENCES spec_ticket_breakdown_item(preview_id, client_id) ON DELETE CASCADE,
    FOREIGN KEY (preview_id, blocked_by_client_id) REFERENCES spec_ticket_breakdown_item(preview_id, client_id) ON DELETE CASCADE
);

CREATE TABLE local_ticket_link (
    ticket_key VARCHAR(80) NOT NULL,
    blocked_by_ticket_key VARCHAR(80) NOT NULL,
    PRIMARY KEY (ticket_key, blocked_by_ticket_key),
    FOREIGN KEY (ticket_key) REFERENCES local_ticket(key) ON DELETE CASCADE,
    FOREIGN KEY (blocked_by_ticket_key) REFERENCES local_ticket(key) ON DELETE CASCADE
);
