CREATE TABLE persona (
  id           varchar(32) PRIMARY KEY,           -- 'lena', 'tom', 'sara', 'paul'
  name         varchar(80) NOT NULL,
  role         varchar(8)  NOT NULL CHECK (role IN ('RE','DEV','QA','PO')),
  avatar_color varchar(16) NOT NULL
);

CREATE TABLE work_item (
  id            uuid PRIMARY KEY,
  key           varchar(32) NOT NULL UNIQUE,
  type          varchar(16) NOT NULL CHECK (type IN ('FEATURE','INCIDENT')),
  category      varchar(16) NOT NULL CHECK (category IN ('FEATURE','REFACTOR','BUGFIX','SECURITY')),
  priority      varchar(8)  NOT NULL CHECK (priority IN ('HIGH','MEDIUM','LOW')),
  title         varchar(200) NOT NULL,
  description   text NOT NULL DEFAULT '',
  change_name   varchar(80) NOT NULL,
  stage         varchar(16) NOT NULL,
  stage_hint    varchar(80),
  ticket_status varchar(24) NOT NULL,
  origin        varchar(16) NOT NULL CHECK (origin IN ('JIRA','MANUAL','MONITORING','ACCEPTANCE')),
  severity      varchar(16),
  related_work_item_id uuid REFERENCES work_item(id),
  created_by    varchar(32) NOT NULL REFERENCES persona(id),
  created_at    timestamptz NOT NULL,
  updated_at    timestamptz NOT NULL,
  archived_at   timestamptz,
  version       bigint NOT NULL DEFAULT 0
);

CREATE TABLE stage_transition (
  id           uuid PRIMARY KEY,
  work_item_id uuid NOT NULL REFERENCES work_item(id) ON DELETE CASCADE,
  persona_id   varchar(32) REFERENCES persona(id),   -- null = System
  from_stage   varchar(16),
  to_stage     varchar(16) NOT NULL,
  reason       varchar(300),
  at           timestamptz NOT NULL
);
CREATE INDEX ix_transition_item ON stage_transition(work_item_id, at);

CREATE TABLE workshop_session (
  id                    uuid PRIMARY KEY,
  work_item_id          uuid NOT NULL UNIQUE REFERENCES work_item(id) ON DELETE CASCADE,
  mode                  varchar(16) NOT NULL DEFAULT 'FULL',
  step                  varchar(16) NOT NULL,
  question_count        int NOT NULL DEFAULT 0,
  challenge_areas_done  jsonb NOT NULL DEFAULT '[]',
  status                varchar(16) NOT NULL DEFAULT 'ACTIVE',
  started_at            timestamptz NOT NULL,
  version               bigint NOT NULL DEFAULT 0
);

CREATE TABLE workshop_message (
  id          uuid PRIMARY KEY,
  session_id  uuid NOT NULL REFERENCES workshop_session(id) ON DELETE CASCADE,
  persona_id  varchar(32) REFERENCES persona(id),
  seq         int NOT NULL,
  step        varchar(16) NOT NULL,
  sender      varchar(8) NOT NULL CHECK (sender IN ('AI','USER')),
  content     text NOT NULL,
  choices     jsonb NOT NULL DEFAULT '[]',
  sources     jsonb NOT NULL DEFAULT '[]',
  answered    boolean NOT NULL DEFAULT false,
  created_at  timestamptz NOT NULL,
  UNIQUE (session_id, seq)
);

CREATE TABLE decision (
  id                     uuid PRIMARY KEY,
  session_id             uuid NOT NULL REFERENCES workshop_session(id) ON DELETE CASCADE,
  message_id             uuid REFERENCES workshop_message(id),
  topic                  varchar(200) NOT NULL,
  text                   text NOT NULL,
  status                 varchar(8) NOT NULL CHECK (status IN ('DECIDED','OPEN')),
  resolved_by_message_id uuid REFERENCES workshop_message(id),
  created_at             timestamptz NOT NULL DEFAULT now(),
  updated_at             timestamptz NOT NULL
);

CREATE TABLE spec_version (
  id                uuid PRIMARY KEY,
  work_item_id      uuid NOT NULL REFERENCES work_item(id) ON DELETE CASCADE,
  version_no        int NOT NULL,
  status            varchar(16) NOT NULL CHECK (status IN ('DRAFT','IN_REVIEW','APPROVED','SUPERSEDED','ARCHIVED')),
  why               text NOT NULL,
  what              text NOT NULL,
  design_md         text NOT NULL DEFAULT '',
  outdated          boolean NOT NULL DEFAULT false,
  changes_requested boolean NOT NULL DEFAULT false,
  merge_request_ref varchar(40),
  created_at        timestamptz NOT NULL,
  version           bigint NOT NULL DEFAULT 0,
  UNIQUE (work_item_id, version_no)
);

CREATE TABLE requirement (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  capability      varchar(60) NOT NULL,
  title           varchar(200) NOT NULL,
  text            text NOT NULL,
  seq             int NOT NULL
);

CREATE TABLE scenario (
  id                   uuid PRIMARY KEY,
  requirement_id       uuid NOT NULL REFERENCES requirement(id) ON DELETE CASCADE,
  title                varchar(200) NOT NULL,
  given_text           text NOT NULL,
  when_text            text NOT NULL,
  then_text            text NOT NULL,
  origin               varchar(16) NOT NULL CHECK (origin IN ('GENERATED','INCIDENT','EXPLORATORY','MANUAL')),
  decision_topics      jsonb NOT NULL DEFAULT '[]',
  added_after_approval boolean NOT NULL DEFAULT false,
  seq                  int NOT NULL,
  version              bigint NOT NULL DEFAULT 0
);

CREATE TABLE spec_task (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  seq             int NOT NULL,
  text            text NOT NULL,
  done            boolean NOT NULL DEFAULT false,
  version         bigint NOT NULL DEFAULT 0
);

CREATE TABLE review_comment (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  persona_id      varchar(32) NOT NULL REFERENCES persona(id),
  anchor_type     varchar(16) NOT NULL CHECK (anchor_type IN ('REQUIREMENT','SCENARIO','GENERAL')),
  anchor_id       uuid,
  text            text NOT NULL,
  resolved        boolean NOT NULL DEFAULT false,
  created_at      timestamptz NOT NULL
);

CREATE TABLE approval (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  persona_id      varchar(32) NOT NULL REFERENCES persona(id),
  role            varchar(8) NOT NULL,
  verdict         varchar(24) NOT NULL CHECK (verdict IN ('APPROVED','CHANGES_REQUESTED')),
  comment         text,
  at              timestamptz NOT NULL,
  UNIQUE (spec_version_id, persona_id)
);

CREATE TABLE llm_call (
  id           uuid PRIMARY KEY,
  work_item_id uuid,
  persona_id   varchar(32),
  purpose      varchar(40) NOT NULL,
  provider     varchar(16) NOT NULL,
  model        varchar(60) NOT NULL,
  tokens_in    int,
  tokens_out   int,
  latency_ms   int NOT NULL,
  status       varchar(16) NOT NULL CHECK (status IN ('OK','ERROR','RETRIED','BLOCKED_BUDGET')),
  created_at   timestamptz NOT NULL
);

CREATE TABLE demo_jira_ticket (
  key         varchar(32) PRIMARY KEY,
  title       varchar(200) NOT NULL,
  type        varchar(16) NOT NULL,     -- Story, Epic, Task, Bug
  priority    varchar(8)  NOT NULL,
  status      varchar(24) NOT NULL,
  description text NOT NULL,
  linked      boolean NOT NULL DEFAULT false,
  module_hint varchar(40)               -- Suchbegriff für den Wiki-Hinweis
);

CREATE TABLE demo_wiki_page (
  path        varchar(120) NOT NULL,
  branch      varchar(40)  NOT NULL,
  title       varchar(200) NOT NULL,
  content_md  text NOT NULL,
  commit_hash varchar(12)  NOT NULL,
  updated_at  timestamptz  NOT NULL,
  search_vector tsvector GENERATED ALWAYS AS (to_tsvector('german', title || ' ' || content_md)) STORED,
  PRIMARY KEY (path, branch)
);
CREATE INDEX ix_wiki_search ON demo_wiki_page USING gin(search_vector);

CREATE TABLE demo_merge_request (
  iid           int PRIMARY KEY,
  title         varchar(200) NOT NULL,
  source_branch varchar(120) NOT NULL,
  target_branch varchar(40)  NOT NULL,
  state         varchar(16)  NOT NULL,
  files         jsonb NOT NULL DEFAULT '[]',
  created_at    timestamptz NOT NULL
);
CREATE SEQUENCE demo_mr_seq START 482;
CREATE SEQUENCE demo_ticket_seq START 385;

-- Ausnahme (Stufe 1): Spring Modulith legt fuer sein JPA-Event-Publikationsregister
-- (spring-modulith-starter-jpa) die Entitaet EVENT_PUBLICATION an. Bei
-- hibernate.ddl-auto=validate muss diese Tabelle bereits existieren, sonst schlaegt
-- der Anwendungsstart fehl. Struktur 1:1 aus dem von Hibernate generierten DDL
-- uebernommen (siehe Task-1-Report fuer Details); das eigentliche Fachschema folgt in Task 2.
CREATE TABLE event_publication (
    id uuid NOT NULL,
    completion_attempts integer NOT NULL,
    completion_date timestamp(6) with time zone,
    event_type varchar(255) NOT NULL,
    last_resubmission_date timestamp(6) with time zone,
    listener_id varchar(255) NOT NULL,
    publication_date timestamp(6) with time zone NOT NULL,
    serialized_event varchar(255) NOT NULL,
    status varchar(255),
    CONSTRAINT event_publication_pkey PRIMARY KEY (id),
    CONSTRAINT event_publication_status_check CHECK (status IN ('PUBLISHED','PROCESSING','COMPLETED','FAILED','RESUBMITTED'))
);
