-- Welle 5: stabile Anforderungs-Identität, Abhängigkeiten, Ticket-Zuordnung und Rückfragen

ALTER TABLE requirement ADD COLUMN requirement_key uuid;
UPDATE requirement SET requirement_key = gen_random_uuid() WHERE requirement_key IS NULL;
ALTER TABLE requirement ALTER COLUMN requirement_key SET NOT NULL;
ALTER TABLE requirement ADD COLUMN depends_on jsonb NOT NULL DEFAULT '[]'::jsonb;

CREATE TABLE requirement_ticket (
  requirement_key       uuid PRIMARY KEY,
  work_item_id          uuid NOT NULL,
  ticket_key            varchar(64),
  marker                varchar(80) NOT NULL UNIQUE,
  state                 varchar(16) NOT NULL,
  content_hash          varchar(64) NOT NULL,
  title                 varchar(300) NOT NULL,
  last_spec_version_id  uuid NOT NULL,
  updated_at            timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE spec_question (
  id               uuid PRIMARY KEY,
  spec_version_id  uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  text             varchar(2000) NOT NULL,
  asked_by         varchar(32) NOT NULL,
  status           varchar(16) NOT NULL,
  answer           varchar(2000),
  answered_by      varchar(32),
  created_at       timestamptz NOT NULL DEFAULT now(),
  answered_at      timestamptz
);
