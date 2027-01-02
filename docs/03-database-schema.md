# Database Schema

## Overview

SpecLab uses PostgreSQL as its primary data store. The schema is version-controlled using Flyway migrations and reflects the Domain-Driven Design principles used in the backend.

**Key Characteristics**:
- Type-safe with CHECK constraints for enums
- JSONB columns for flexible data structures
- Foreign key constraints for referential integrity
- Timestamps (timestamptz) for audit trails
- Versioning fields (`version` bigint) for optimistic locking

## Core Entities

### persona
User/team member profile with role information.

```sql
CREATE TABLE persona (
  id           varchar(32) PRIMARY KEY,  -- 'lena', 'tom', 'sara', 'paul'
  name         varchar(80) NOT NULL,
  role         varchar(8)  NOT NULL CHECK (role IN ('RE','DEV','QA','PO')),
  avatar_color varchar(16) NOT NULL
);
```

**Columns**:
- `id` — Unique persona identifier (string, e.g., 'lena')
- `name` — Display name (e.g., 'Lena Müller')
- `role` — Professional role: RE (Requirements Engineer), DEV (Developer), QA (Tester), PO (Product Owner)
- `avatar_color` — UI color for avatar display

**Used By**: All modules for tracking who performed actions (creator, approver, reviewer)

---

### work_item
Central entity representing features, incidents, and work to be done.

```sql
CREATE TABLE work_item (
  id                 uuid PRIMARY KEY,
  key                varchar(32) NOT NULL UNIQUE,
  type               varchar(16) NOT NULL CHECK (type IN ('FEATURE','INCIDENT')),
  category           varchar(16) NOT NULL CHECK (category IN ('FEATURE','REFACTOR','BUGFIX','SECURITY')),
  priority           varchar(8)  NOT NULL CHECK (priority IN ('HIGH','MEDIUM','LOW')),
  title              varchar(200) NOT NULL,
  description        text NOT NULL DEFAULT '',
  change_name        varchar(80) NOT NULL,
  stage              varchar(16) NOT NULL,
  stage_hint         varchar(80),
  ticket_status      varchar(24) NOT NULL,
  origin             varchar(16) NOT NULL CHECK (origin IN ('JIRA','MANUAL','MONITORING','ACCEPTANCE')),
  severity           varchar(16),
  related_work_item_id uuid REFERENCES work_item(id),
  created_by         varchar(32) NOT NULL REFERENCES persona(id),
  created_at         timestamptz NOT NULL,
  updated_at         timestamptz NOT NULL,
  archived_at        timestamptz,
  version            bigint NOT NULL DEFAULT 0
);
```

**Columns**:
- `id` — Unique work item UUID
- `key` — Business key (e.g., 'PROJ-347', 'INC-001')
- `type` — FEATURE or INCIDENT
- `category` — Work classification: FEATURE, REFACTOR, BUGFIX, SECURITY
- `priority` — HIGH, MEDIUM, LOW
- `title` — Display title
- `description` — Detailed description
- `change_name` — Friendly name for the change
- `stage` — Current workflow stage (DRAFT, APPROVAL, IMPLEMENTATION, ACCEPTANCE, RELEASED)
- `stage_hint` — Optional hint about current stage
- `ticket_status` — Status in external ticket system
- `origin` — Where the work originated (JIRA, MANUAL, MONITORING, ACCEPTANCE)
- `severity` — Issue severity if applicable
- `related_work_item_id` — Link to related work item
- `created_by` — Persona who created the work item
- `created_at`, `updated_at` — Timestamps
- `archived_at` — Archive timestamp (null if not archived)
- `version` — For optimistic locking

---

### stage_transition
Audit trail of work item stage changes.

```sql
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
```

**Purpose**: Track who moved a work item to which stage and when.

---

## Specification Entities

### spec_version
Specification document with versioning.

```sql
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
```

---

### requirement
Requirements within a spec version.

```sql
CREATE TABLE requirement (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  capability      varchar(60) NOT NULL,
  title           varchar(200) NOT NULL,
  text            text NOT NULL,
  seq             int NOT NULL
);
```

---

### scenario
Acceptance criteria/test scenarios for requirements.

```sql
CREATE TABLE scenario (
  id                   uuid PRIMARY KEY,
  requirement_id       uuid NOT NULL REFERENCES requirement(id) ON DELETE CASCADE,
  title                varchar(200) NOT NULL,
  given_text           text NOT NULL,    -- BDD Given
  when_text            text NOT NULL,    -- BDD When
  then_text            text NOT NULL,    -- BDD Then
  origin               varchar(16) NOT NULL CHECK (origin IN ('GENERATED','INCIDENT','EXPLORATORY','MANUAL')),
  decision_topics      jsonb NOT NULL DEFAULT '[]',
  added_after_approval boolean NOT NULL DEFAULT false,
  seq                  int NOT NULL,
  version              bigint NOT NULL DEFAULT 0
);
```

---

### spec_task
Implementation tasks derived from spec.

```sql
CREATE TABLE spec_task (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  seq             int NOT NULL,
  text            text NOT NULL,
  done            boolean NOT NULL DEFAULT false,
  version         bigint NOT NULL DEFAULT 0
);
```

---

## Workshop Entities

### workshop_session
AI-facilitated specification discovery session.

```sql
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
```

---

### workshop_message
Messages (questions and answers) in a workshop session.

```sql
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
```

---

### decision
Decisions captured during workshop.

```sql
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
```

---

## Review, Approval, Acceptance & Release Entities

### review_comment
Comments on spec during review.

```sql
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
```

---

### approval & gate1_approval
Approval decisions by gate reviewers (`approval` in `V1__schema.sql` for review module verdicts; `gate1_approval` in `V3__stufe2.sql` for Gate 1 approvals).

```sql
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
```

---

### acceptance
Gate 2 acceptance decisions by QA/RE/PO (`V3__stufe2.sql`).

```sql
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
```

---

### release & demo_phase
Gate 3 release tracking and 3-phase demo simulation (`V3__stufe2.sql`).

```sql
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
```

---

### changelog & ask_code_log
Changelog entries per spec version and "Frag den Code" query log (`V3__stufe2.sql`).

```sql
CREATE TABLE changelog (
  id              uuid PRIMARY KEY,
  spec_version_id uuid NOT NULL REFERENCES spec_version(id) ON DELETE CASCADE,
  title           varchar(200) NOT NULL,
  description     text NOT NULL,
  changed_by      varchar(32) REFERENCES persona(id),
  changed_at      timestamptz NOT NULL,
  entry_type      varchar(16) NOT NULL CHECK (entry_type IN ('CREATED','APPROVED','ACCEPTED','RELEASED','UPDATED'))
);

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
```

---

## Workflow Engine Entities (`V4__create_workflow_tables.sql`)

### workflow_templates
Immutable, versioned workflow definitions stored as JSONB.

```sql
CREATE TABLE workflow_templates (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  template_key VARCHAR(50) NOT NULL UNIQUE,
  name VARCHAR(200) NOT NULL,
  version VARCHAR(20) NOT NULL,
  definition JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

**Built-in `template_key` values**: `standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`.

---

### workflow_instances
One active workflow instance per `work_item`, tracking its current stage and entry timestamp.

```sql
CREATE TABLE workflow_instances (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  work_item_id UUID NOT NULL UNIQUE REFERENCES work_item(id) ON DELETE CASCADE,
  template_id UUID NOT NULL REFERENCES workflow_templates(id),
  current_stage VARCHAR(50) NOT NULL,
  stage_entered_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

---

### workflow_approvals
Audit log of approval decisions (`APPROVED`, `REJECTED`, `ABSTAIN`) per workflow instance.

```sql
CREATE TABLE workflow_approvals (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  workflow_instance_id UUID NOT NULL REFERENCES workflow_instances(id) ON DELETE CASCADE,
  persona_id VARCHAR(32) NOT NULL REFERENCES persona(id) ON DELETE CASCADE,
  decision VARCHAR(20) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED', 'ABSTAIN')),
  comment TEXT,
  decided_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

---

### workflow_events
Immutable audit trail of workflow state changes (`WorkflowStarted`, `StageChanged`, `ApprovalRecorded`, `Resubmitted`, `Escalated`, etc.).

```sql
CREATE TABLE workflow_events (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  workflow_instance_id UUID NOT NULL REFERENCES workflow_instances(id) ON DELETE CASCADE,
  event_type VARCHAR(100) NOT NULL,
  from_stage VARCHAR(50),
  to_stage VARCHAR(50),
  triggered_by VARCHAR(50) NOT NULL CHECK (triggered_by IN ('USER', 'EVENT', 'TIMEOUT', 'ESCALATION')),
  details JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

---

## AI & Integration Entities

### llm_call
Audit trail of LLM API calls.

```sql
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
```

---

### local_ticket, local_wiki_page, local_merge_request
Local records for tickets, documentation wiki pages (with German full-text search index), and merge requests, read and written by the `LocalTicketAdapter`, `LocalWikiAdapter` and `LocalRepoAdapter`. The tables were created as `demo_*` in `V1` and renamed in `V13`; they start empty.

---

## Identity Entities (`V6__identity.sql`)

### app_users
Login accounts. Each account is linked to exactly one persona.

```sql
CREATE TABLE app_users (
  id            uuid PRIMARY KEY,
  username      varchar(64)  NOT NULL UNIQUE,
  password_hash varchar(100) NOT NULL,
  persona_id    varchar(32)  NOT NULL UNIQUE REFERENCES persona(id),
  admin         boolean      NOT NULL DEFAULT false,
  enabled       boolean      NOT NULL DEFAULT true,
  created_at    timestamptz  NOT NULL DEFAULT now(),
  sso_issuer    varchar(512),   -- V39
  sso_subject   varchar(255),   -- V39
  CONSTRAINT ck_app_users_sso CHECK ((sso_issuer IS NULL) = (sso_subject IS NULL))
);
CREATE UNIQUE INDEX uq_app_users_sso ON app_users (sso_issuer, sso_subject);
```

- `password_hash` — BCrypt hash, never the plain password
- `persona_id` — the persona this account acts as (unique: one account per persona)
- `admin` — may manage accounts and read admin-only actuator endpoints
- `enabled` — disabled accounts cannot log in, neither locally nor via SSO; disabling ends their sessions and suspends their API tokens
- `sso_issuer`, `sso_subject` — identity at the IdP (`iss` and `sub`); both set or both null

### SPRING_SESSION, SPRING_SESSION_ATTRIBUTES
Spring Session JDBC tables (verbatim schema from `spring-session-jdbc`). Flyway owns them (`spring.session.jdbc.initialize-schema: never`). 

---

## Infrastructure Entities

### event_publication
Spring Modulith event publication registry ensuring reliable delivery of domain events across modules.

---

## Migrations

Migrations live in two Flyway locations under `backend/src/main/resources/`:

**`db/migration/` — schema only, runs in every environment**
- `V1__schema.sql` — Initial schema with core Stufe 1 entities (`persona`, `work_item`, `spec_version`, `workshop_session`, `review_comment`, `approval`, etc.)
- `V3__stufe2.sql` — Stufe 2 entities (`gate1_approval`, `acceptance`, `release`, `demo_phase`, `changelog`, `ask_code_log`)
- `V4__create_workflow_tables.sql` — Workflow engine tables (`workflow_templates`, `workflow_instances`, `workflow_approvals`, `workflow_events`) and performance indexes
- `V6__identity.sql` — Accounts (`app_users`) and Spring Session JDBC tables
- `V7`–`V38` — Jira link, projects, API tokens, audit log, retention, knowledge base, outboxes, webhooks, triage, cycles, sub-issues, roadmap, stage labels (see the file names in `db/migration/`; no `V29` there, it is a test fixture)
- `V39__sso_identity.sql` — SSO identity on `app_users` (`sso_issuer`, `sso_subject`)

**Test fixtures** (`backend/src/test/resources/db/fixtures/`, not part of the application) — loaded by the test suite only
- `V2__seed.sql` — Personas, work items, tickets, wiki pages, merge requests
- `V5__workflow_seed.sql` — Workflow template rows and workflow instances/approvals/events
- `V29__reviewer_seed.sql` — Reviewer persona

The built-in workflow templates themselves (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`) are loaded at runtime from `classpath:workflows/*.json` by `TemplateService`, so they are available in production too.

A database therefore has the full schema but no personas or work items; the first persona is provisioned for the bootstrap admin.

**To add a new migration**:
1. Pick the next free version (currently `V40`)
2. Schema → `db/migration/V40__description.sql`
3. Migrations run automatically on startup (and in tests via Testcontainers)

---

Next: See **[Development Guide](./04-development-guide.md)** for setup and development instructions.
