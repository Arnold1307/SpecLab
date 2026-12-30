-- Approval (Gate 1): RE und DEV geben die Spec frei
-- Hinweis: Die Stufe-1-Tabelle "approval" (V1__schema.sql, review-Modul) belegt bereits
-- diesen Namen für das bisherige Verdict-basierte Gate-1-Schema. Um die bestehende
-- Funktionalität (review-Modul, ApprovalPolicy, Board/MyDay) nicht zu brechen, heißt die
-- neue Stufe-2-Tabelle "gate1_approval". Die Java-Klasse bleibt exakt wie in der Aufgabe
-- spezifiziert (de.acme.speclab.approval.domain.Approval).
CREATE TABLE gate1_approval (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  role            varchar(8) NOT NULL CHECK (role IN ('RE','DEV','QA','PO')),
  persona_id      varchar(32) NOT NULL REFERENCES persona(id),
  approved_at     timestamptz NOT NULL,
  comment         text NOT NULL DEFAULT '',
  version         bigint NOT NULL DEFAULT 0,
  UNIQUE (spec_version_id, persona_id)
);
CREATE INDEX ix_gate1_approval_persona ON gate1_approval(persona_id);

-- Acceptance (Gate 2): QA + RE akzeptieren, optional Nachtest
CREATE TABLE acceptance (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  role            varchar(8) NOT NULL CHECK (role IN ('RE','QA','PO')),
  persona_id      varchar(32) NOT NULL REFERENCES persona(id),
  status          varchar(16) NOT NULL CHECK (status IN ('PENDING','ACCEPTED','RETEST_NEEDED')),
  accepted_at     timestamptz,
  retest_reason   text,
  comment         text NOT NULL DEFAULT '',
  version         bigint NOT NULL DEFAULT 0,
  UNIQUE (spec_version_id, persona_id)
);
CREATE INDEX ix_acceptance_persona ON acceptance(persona_id);

-- Release: Freigabe nach Production
CREATE TABLE release (
  id                    uuid PRIMARY KEY,
  work_item_id          uuid NOT NULL UNIQUE REFERENCES work_item(id) ON DELETE CASCADE,
  spec_version_id       uuid NOT NULL REFERENCES spec_version(id),
  status                varchar(16) NOT NULL CHECK (status IN ('IN_DEMO','DEMO_DONE','IN_DEPLOYMENT','DEPLOYED','RELEASED')),
  released_at           timestamptz,
  deployed_to_prod_at   timestamptz,
  merge_commit_sha      varchar(40),
  version               bigint NOT NULL DEFAULT 0
);

-- DemoPhase: Simulation der Umsetzung in 3 Phasen
CREATE TABLE demo_phase (
  id              uuid PRIMARY KEY,
  release_id      uuid NOT NULL REFERENCES release(id) ON DELETE CASCADE,
  phase           varchar(20) NOT NULL CHECK (phase IN ('DESIGN_REVIEW','BUILD','DEPLOY')),
  started_at      timestamptz NOT NULL,
  completed_at    timestamptz,
  persona_id      varchar(32) REFERENCES persona(id),
  simulator_notes text,
  version         bigint NOT NULL DEFAULT 0,
  UNIQUE (release_id, phase)
);

-- Changelog: Einträge pro Spec-Version für Archiv-Ansicht
CREATE TABLE changelog (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  title           varchar(200) NOT NULL,
  description     text NOT NULL,
  changed_by      varchar(32) REFERENCES persona(id),
  changed_at      timestamptz NOT NULL,
  entry_type      varchar(16) NOT NULL CHECK (entry_type IN ('CREATED','APPROVED','ACCEPTED','RELEASED','UPDATED'))
);
CREATE INDEX ix_changelog_spec ON changelog(spec_version_id, changed_at DESC);

-- AskCode-Log: Query-Verlauf für "Frag den Code" Feature
CREATE TABLE ask_code_log (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  persona_id      varchar(32) NOT NULL REFERENCES persona(id),
  question        text NOT NULL,
  answer          text,
  sources         jsonb NOT NULL DEFAULT '[]',
  ai_model        varchar(32),
  duration_ms     int,
  queried_at      timestamptz NOT NULL
);
CREATE INDEX ix_ask_code_spec ON ask_code_log(spec_version_id);
