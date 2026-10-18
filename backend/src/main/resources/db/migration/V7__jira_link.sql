-- Phase D: which Jira tickets are linked to a feature. Link state lives in SpecLab; Jira is never written
-- to beyond status transitions. A feature's work item key equals its ticket key, so no FK is needed.
CREATE TABLE jira_link (
  ticket_key varchar(32) PRIMARY KEY,
  linked_at  timestamptz NOT NULL DEFAULT now()
);

-- Cursor for inbound polling (JiraPollingJob, Task 6). Single row.
CREATE TABLE jira_sync_state (
  id           int PRIMARY KEY CHECK (id = 1),
  last_updated timestamptz
);
INSERT INTO jira_sync_state (id) VALUES (1);
