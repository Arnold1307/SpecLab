-- Phase D: failure state of the Jira poll, read by GET /api/integrations/jira/status.
ALTER TABLE jira_sync_state
  ADD COLUMN consecutive_failures int NOT NULL DEFAULT 0,
  ADD COLUMN next_attempt_at      timestamptz,
  ADD COLUMN last_error           varchar(255),
  ADD COLUMN last_error_at        timestamptz,
  ADD COLUMN last_success_at      timestamptz;
