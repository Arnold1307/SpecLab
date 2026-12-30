-- WS-25 A-1: sdlc-event/v1 Ereignisse (spec.approved) werden in derselben Transaktion eingereiht
-- wie die Freigabe und danach vom Relay an company-mcp gesendet. event_id wird beim Einreihen vergeben.
CREATE TABLE spec_event_outbox (
    event_id uuid PRIMARY KEY,
    event_type text NOT NULL,
    spec_version_id uuid NOT NULL,
    body jsonb NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING','SENDING','DELIVERED','REJECTED','FAILED')),
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    receiver_receipt jsonb,
    last_error text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX spec_event_outbox_pending_idx ON spec_event_outbox(next_attempt_at, created_at)
    WHERE status = 'PENDING';
