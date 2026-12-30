CREATE TABLE api_token (
    id UUID PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    prefix VARCHAR(16) NOT NULL,
    creator_persona_id VARCHAR(32) NOT NULL,
    project_id UUID REFERENCES project(id) ON DELETE CASCADE,
    scopes VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE,
    last_used_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_api_token_hash ON api_token(token_hash);
CREATE INDEX idx_api_token_creator ON api_token(creator_persona_id);
