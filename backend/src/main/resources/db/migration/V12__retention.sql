-- Migration V12: Retention columns for llm_call
ALTER TABLE llm_call ADD COLUMN IF NOT EXISTS prompt_text text;
ALTER TABLE llm_call ADD COLUMN IF NOT EXISTS response_text text;
CREATE INDEX idx_llm_call_retention ON llm_call(created_at);
ALTER TABLE app_users ADD COLUMN disabled_at timestamptz;
-- Existing disabled accounts start their waiting period at migration time.
UPDATE app_users SET disabled_at = now() WHERE enabled = false;
ALTER TABLE app_users ADD COLUMN auditor boolean NOT NULL DEFAULT false;
ALTER TABLE spec_version ADD COLUMN created_by varchar(32) REFERENCES persona(id);
