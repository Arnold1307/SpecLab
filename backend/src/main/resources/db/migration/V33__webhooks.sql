-- Webhooks: ausgehende, signierte Benachrichtigungen bei Domänen-Ereignissen.
-- Das Geheimnis liegt verschlüsselt (SecretCipher, AES-GCM) und wird nur einmal bei der Anlage angezeigt.
CREATE TABLE webhook_subscription (
    id            uuid PRIMARY KEY,
    name          text NOT NULL,
    url           text NOT NULL,
    secret_enc    text NOT NULL,
    event_types   jsonb NOT NULL,
    enabled       boolean NOT NULL DEFAULT true,
    created_by    text NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE webhook_delivery (
    id                uuid PRIMARY KEY,
    subscription_id   uuid NOT NULL REFERENCES webhook_subscription(id) ON DELETE CASCADE,
    event_type        text NOT NULL,
    body              jsonb NOT NULL,
    status            text NOT NULL CHECK (status IN ('PENDING','SENDING','DELIVERED','REJECTED','FAILED')),
    attempts          integer NOT NULL DEFAULT 0,
    next_attempt_at   timestamptz NOT NULL DEFAULT now(),
    last_status       integer,
    last_error        text,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX webhook_delivery_due_idx ON webhook_delivery(next_attempt_at, created_at)
    WHERE status IN ('PENDING', 'SENDING');
CREATE INDEX webhook_delivery_subscription_idx ON webhook_delivery(subscription_id, created_at DESC);
