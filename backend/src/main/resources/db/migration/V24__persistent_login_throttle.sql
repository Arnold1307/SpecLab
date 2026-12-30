CREATE TABLE login_throttle_state (
    key_hash CHAR(64) PRIMARY KEY,
    failure_count INTEGER NOT NULL CHECK (failure_count > 0),
    window_started_at TIMESTAMPTZ NOT NULL,
    locked_until TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_login_throttle_updated_at ON login_throttle_state (updated_at);
