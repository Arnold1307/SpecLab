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
- `stage` — Current workflow stage (SPECIFICATION, DEVELOPMENT, QA, RELEASE, ACCEPTANCE, ARCHIVED)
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

**Columns**:
- `id` — Unique spec version UUID
- `work_item_id` — Parent work item
- `version_no` — Version number (1, 2, 3...)
- `status` — DRAFT, IN_REVIEW, APPROVED, SUPERSEDED, ARCHIVED
- `why` — Business rationale
- `what` — What to build (requirements summary)
- `design_md` — Design document in Markdown
- `outdated` — Flag if replaced by newer version
- `changes_requested` — Flag if reviewer requested changes
- `merge_request_ref` — Link to merge request (e.g., 'MR-482')
- `created_at` — Version creation timestamp
- `version` — Optimistic locking version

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

**Purpose**: List of requirements for a specification.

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

**Purpose**: BDD-style acceptance scenarios for testing.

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

**Columns**:
- `mode` — FULL, FOCUSED, QUICK (session depth)
- `step` — Current step: CHALLENGE_AREAS, REQUIREMENTS, EDGE_CASES, VERIFICATION
- `challenge_areas_done` — JSONB array of addressed challenges
- `status` — ACTIVE, COMPLETED, ABANDONED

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

**Purpose**: Conversation history between AI and team during workshop.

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

**Purpose**: Track architectural and functional decisions made during workshop.

---

## Review & Approval Entities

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

**Purpose**: Structured feedback on specs.

---

### approval
Approval decision by a gate reviewer.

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
```

**Purpose**: Track approval decisions at each gate.

---

## AI & Integration Entities

### llm_call
Audit trail of LLM API calls.

```sql
CREATE TABLE llm_call (
  id           uuid PRIMARY KEY,
  work_item_id uuid,
  persona_id   varchar(32),
  purpose      varchar(40) NOT NULL,  -- 'generate_questions', 'generate_spec', 'understand_ticket'
  provider     varchar(16) NOT NULL,  -- 'anthropic', 'scripted'
  model        varchar(60) NOT NULL,  -- 'claude-sonnet-5'
  tokens_in    int,
  tokens_out   int,
  latency_ms   int NOT NULL,
  status       varchar(16) NOT NULL CHECK (status IN ('OK','ERROR','RETRIED','BLOCKED_BUDGET')),
  created_at   timestamptz NOT NULL
);
```

**Purpose**: Track AI usage for monitoring, cost, and debugging.

---

### demo_jira_ticket
Demo data: simulated Jira tickets.

```sql
CREATE TABLE demo_jira_ticket (
  key              varchar(32) PRIMARY KEY,
  title            varchar(200) NOT NULL,
  type             varchar(16) NOT NULL,
  priority         varchar(8)  NOT NULL,
  status           varchar(24) NOT NULL,
  description      text NOT NULL,
  linked           boolean NOT NULL DEFAULT false,
  module_hint      varchar(40)
);
```

---

### demo_wiki_page
Demo data: simulated wiki/documentation pages with full-text search.

```sql
CREATE TABLE demo_wiki_page (
  path           varchar(120) NOT NULL,
  branch         varchar(40)  NOT NULL,
  title          varchar(200) NOT NULL,
  content_md     text NOT NULL,
  commit_hash    varchar(12)  NOT NULL,
  updated_at     timestamptz  NOT NULL,
  search_vector  tsvector GENERATED ALWAYS AS (to_tsvector('german', title || ' ' || content_md)) STORED,
  PRIMARY KEY (path, branch)
);
CREATE INDEX ix_wiki_search ON demo_wiki_page USING gin(search_vector);
```

**Purpose**: Full-text search for documentation context during AI operations.

---

### demo_merge_request
Demo data: simulated merge/pull requests.

```sql
CREATE TABLE demo_merge_request (
  iid            int PRIMARY KEY,
  title          varchar(200) NOT NULL,
  source_branch  varchar(120) NOT NULL,
  target_branch  varchar(40)  NOT NULL,
  state          varchar(16)  NOT NULL,
  files          jsonb NOT NULL DEFAULT '[]',
  created_at     timestamptz NOT NULL
);
```

---

## Infrastructure Entities

### event_publication
Spring Modulith event publication registry.

```sql
CREATE TABLE event_publication (
  id                     uuid NOT NULL PRIMARY KEY,
  completion_attempts    integer NOT NULL,
  completion_date        timestamp(6) with time zone,
  event_type             varchar(255) NOT NULL,
  last_resubmission_date timestamp(6) with time zone,
  listener_id            varchar(255) NOT NULL,
  publication_date       timestamp(6) with time zone NOT NULL,
  serialized_event       varchar(255) NOT NULL,
  status                 varchar(255) CHECK (status IN ('PUBLISHED','PROCESSING','COMPLETED','FAILED','RESUBMITTED'))
);
```

**Purpose**: Ensures reliable delivery of domain events across modules (Spring Modulith infrastructure).

---

## Entity Relationship Diagram

```
                    persona
                       △
                       │
        ┌──────────────┼──────────────┐
        │              │              │
    created_by      persona_id    approver_id
        │              │              │
    work_item──────workshop_session──decision
        │              │
    work_item_id  session_id
        │              │
    stage_transition  workshop_message
        │
    work_item_id
        │
    spec_version
        ├─→ requirement
        │       └─→ scenario
        ├─→ spec_task
        ├─→ review_comment
        └─→ approval

    work_item ←─→ llm_call (audit trail)
    work_item ←─→ stage_transition (audit trail)
```

## Data Lifecycle

### Work Item Lifecycle
```
SPECIFICATION ──→ DEVELOPMENT ──→ QA ──→ RELEASE ──→ ACCEPTANCE ──→ ARCHIVED
  (Spec)           (Dev)      (QA)    (Release)    (Tests)      (History)
```

### Specification Lifecycle
```
DRAFT ──→ IN_REVIEW ──→ APPROVED ──→ RELEASED
       (Feedback)    (Gate approval)
                           ↓
                    SUPERSEDED (if new version)
                           ↓
                       ARCHIVED
```

## Migrations

Database schema changes are version-controlled in `backend/src/main/resources/db/migration/`:

- `V1__schema.sql` — Initial schema with all core entities

**To add a new migration**:
1. Create `V<N>__description.sql`
2. Add SQL statements
3. Run `./backend/mvnw flyway:migrate` (or automatic on startup)

## Performance Indexes

```sql
CREATE INDEX ix_transition_item ON stage_transition(work_item_id, at);
CREATE INDEX ix_wiki_search ON demo_wiki_page USING gin(search_vector);
```

Consider adding indexes for:
- `spec_version(work_item_id, version_no)` — Frequently queried
- `workshop_message(session_id, seq)` — Message retrieval
- `requirement(spec_version_id)` — Requirements listing

---

Next: See **[Development Guide](./04-development-guide.md)** for setup and development instructions.
