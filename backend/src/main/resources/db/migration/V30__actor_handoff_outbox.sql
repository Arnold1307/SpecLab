CREATE TABLE actor_handoff_outbox (
    event_id uuid PRIMARY KEY,
    spec_version_id uuid NOT NULL REFERENCES spec_version(id),
    actor text NOT NULL,
    sha256 text NOT NULL,
    markdown text NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING','SENDING','ACCEPTED','REJECTED','FAILED')),
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    receiver_receipt jsonb,
    last_error text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX actor_handoff_outbox_pending_idx ON actor_handoff_outbox(next_attempt_at, created_at)
    WHERE status = 'PENDING';
