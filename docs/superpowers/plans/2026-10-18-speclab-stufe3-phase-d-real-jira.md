# Stufe 3 Phase D: Real Jira Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the demo ticket adapter with a Jira Cloud adapter for linked tickets only: outbound status sync, inbound polling, visible divergence, no silent failures.

**Architecture:** A profile-switched `JiraTicketSystem` implements the existing `TicketSystem` port (`integration/`). A thin `JiraClient` wraps Jira REST v3 with `RestClient` and Basic auth. Link state lives in SpecLab (`jira_link`), not in Jira. Inbound sync keeps today's `WorkflowJiraSyncService.syncFromJira` as the single entry point and adds a polling job that feeds it. Divergence is recorded as a workflow event, never force-applied.

**Tech Stack:** Spring Boot 4.1.1 (`RestClient`, `@Scheduled`, `@ConditionalOnProperty`), Flyway, JUnit 5, `MockRestServiceServer`, Testcontainers PostgreSQL.

**Spec:** `docs/superpowers/specs/2026-10-16-speclab-stufe3-de-prototyping-design.md` (section 6.2 D, section 6.3 D, section 7 "Left to the builder")

## Global Constraints

- Write scope toward Jira is link-only: SpecLab never creates issues in Jira (spec 6.2 D).
- Jira Cloud REST API v3, Basic auth with email and API token from environment (spec 6.2 D).
- Demo adapters and the real adapter never coexist (spec 6.2 D).
- The API token is never committed, never logged, never returned by any endpoint.
- Sandbox site URL, project key and token are supplied out-of-band at setup. Tests never call the real Jira.
- Module boundaries: `integration` exposes only its API package; Spring Modulith tests must stay green.
- Full backend suite stays green after every task (`./mvnw test`).

## Review Focus

1. **Ticket already linked to another feature** (`ticket_key` is linked twice): link must be rejected with a readable error, not a DB exception.
2. **Jira unreachable or token revoked during outbound sync**: the status change in SpecLab stays, a failure event is written to the workflow audit trail, and the UI-visible state shows the failure. No silent log-only failure.
3. **Jira status without a matching stage** (manual transition in Jira to a status the template does not know): recorded as divergence, workflow stays where it is.
4. **Two stages sharing one Jira status**: first-in-list ambiguity must not move the workflow silently; the divergence is recorded with both candidate stages.
5. **Polling cursor after a failed poll**: the cursor advances only after all changes of that poll were processed, so a restart re-reads instead of skipping.

Each line gets its test in the owning task below.

---

## File Structure

- Create: `backend/src/main/resources/db/migration/V7__jira_link.sql` — `jira_link`, `jira_sync_state`
- Create: `backend/src/main/java/de/acme/speclab/integration/infrastructure/JiraProperties.java`
- Create: `backend/src/main/java/de/acme/speclab/integration/infrastructure/JiraClient.java`
- Create: `backend/src/main/java/de/acme/speclab/integration/infrastructure/JiraTicketSystem.java`
- Create: `backend/src/main/java/de/acme/speclab/integration/infrastructure/JiraLinkRepository.java`
- Create: `backend/src/main/java/de/acme/speclab/workflow/application/JiraPollingJob.java`
- Modify: `backend/src/main/java/de/acme/speclab/integration/infrastructure/DemoTicketAdapter.java` — add `@ConditionalOnProperty`
- Modify: `backend/src/main/java/de/acme/speclab/workflow/application/WorkflowJiraSyncService.java` — divergence + failure events
- Modify: `backend/src/main/java/de/acme/speclab/feature/application/TicketStatusSync.java` — or remove (see Task 5)
- Modify: `backend/src/main/resources/application.yml` — `speclab.jira.*` block
- Modify: `docs/08-operations.md` — Jira section
- Test: `backend/src/test/java/de/acme/speclab/integration/infrastructure/JiraClientTest.java`
- Test: `backend/src/test/java/de/acme/speclab/integration/infrastructure/JiraTicketSystemTest.java`
- Test: `backend/src/test/java/de/acme/speclab/integration/infrastructure/JiraProfileSwitchTest.java`
- Test: `backend/src/test/java/de/acme/speclab/workflow/JiraDivergenceTest.java`
- Test: `backend/src/test/java/de/acme/speclab/workflow/JiraPollingJobTest.java`

---

### Task 1: Profile switch and configuration

**Files:**
- Create: `integration/infrastructure/JiraProperties.java`
- Modify: `integration/infrastructure/DemoTicketAdapter.java`, `application.yml`
- Test: `integration/infrastructure/JiraProfileSwitchTest.java`

**Interfaces:**
- Produces: `@ConfigurationProperties("speclab.jira")` record `JiraProperties(boolean enabled, URI baseUrl, String email, String apiToken, String projectKey, Duration pollInterval, Map<String, String> statusTransitions)`. `enabled` defaults to `false`.

- [ ] **Step 1: Write the failing test.** `ApplicationContextRunner` with `JiraTicketSystemConfig`-style conditions. Assertions: with `speclab.jira.enabled=false` (or unset) the bean `DemoTicketAdapter` exists and no `JiraTicketSystem` bean exists; with `enabled=true` the reverse. With `enabled=true` and blank `apiToken`, context fails with message containing `SPECLAB_JIRA_API_TOKEN`.
- [ ] **Step 2: Run it, expect FAIL** (`./mvnw test -Dtest=JiraProfileSwitchTest`).
- [ ] **Step 3: Implement.** `DemoTicketAdapter` gets `@ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "false", matchIfMissing = true)`. `JiraTicketSystem` gets the opposite condition. `JiraProperties` validates `apiToken`, `baseUrl`, `projectKey` when enabled, using `@Validated` and `@NotBlank` / `@Pattern` (`^[A-Z][A-Z0-9]+$`).
  `application.yml`: `speclab.jira.enabled: ${SPECLAB_JIRA_ENABLED:false}`, `base-url: ${SPECLAB_JIRA_BASE_URL:}`, `email: ${SPECLAB_JIRA_EMAIL:}`, `api-token: ${SPECLAB_JIRA_API_TOKEN:}`, `project-key: ${SPECLAB_JIRA_PROJECT_KEY:}`, `poll-interval: ${SPECLAB_JIRA_POLL_INTERVAL:60s}`.
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** `feat(integration): switch ticket adapter by speclab.jira.enabled`

---

### Task 2: Jira REST client

**Files:**
- Create: `integration/infrastructure/JiraClient.java`
- Test: `integration/infrastructure/JiraClientTest.java`

**Interfaces:**
- Consumes: `JiraProperties` (Task 1)
- Produces:
  - `record JiraIssue(String key, String summary, String description, String issueType, String priority, String statusName, Instant updated)`
  - `record JiraTransition(String id, String toStatusName)`
  - `List<JiraIssue> searchByJql(String jql, int max)`
  - `Optional<JiraIssue> getIssue(String key)`
  - `List<JiraTransition> transitions(String key)`
  - `void transition(String key, String transitionId)`

- [ ] **Step 1: Write failing tests with `MockRestServiceServer`.** One test per method. Assert the request method, path and header `Authorization: Basic base64(email:token)`:
  - `searchByJql` calls `GET /rest/api/3/search/jql?jql=...&maxResults=...&fields=summary,status,issuetype,priority,updated,description`.
  - `getIssue` returns empty on HTTP 404.
  - `transitions` maps `transitions[].id` and `transitions[].to.name`.
  - `transition` sends `POST /rest/api/3/issue/{key}/transitions` with body `{"transition":{"id":"..."}}` and expects 204.
  - A 401 response throws `JiraUnavailableException` (new, in `integration.infrastructure`), message without the token.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement** with `RestClient` built from `JiraProperties`. Verify the search endpoint path against current Jira Cloud docs before implementing (the old `/rest/api/3/search` is deprecated); record the verified path in the test comment.
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** `feat(integration): add Jira Cloud REST client`

---

### Task 3: Link state and JiraTicketSystem

**Files:**
- Modify: `db/migration/V7__jira_link.sql` (full DDL), create `integration/infrastructure/JiraLinkRepository.java`, `integration/infrastructure/JiraTicketSystem.java`
- Test: `integration/infrastructure/JiraTicketSystemTest.java` (Testcontainers)

**Interfaces:**
- Consumes: `JiraClient` (Task 2)
- Produces: `JiraTicketSystem implements TicketSystem` with
  - `listOpen(type, priority, query)`: JQL `project = {key} AND statusCategory != Done AND NOT key in (linked keys)`, plus optional filters, mapped to `TicketView` with `linked=false`.
  - `get(key)`: `TicketView` with `linked` from `jira_link`.
  - `create(draft)`: throws `DomainRuleViolation("Tickets werden in SpecLab nur verknüpft, nicht angelegt.")`.
  - `updateStatus(key, status)`: resolves the transition whose `toStatusName` equals the status, calls `transition`. Throws if no transition matches.
  - `link(key)`: inserts into `jira_link`; throws `DomainRuleViolation` if the key is already linked.

V7 DDL:
```sql
CREATE TABLE jira_link (
  ticket_key   varchar(32) PRIMARY KEY,
  work_item_id uuid        REFERENCES work_item(id),
  linked_at    timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE jira_sync_state (
  id           int PRIMARY KEY CHECK (id = 1),
  last_updated timestamptz
);
INSERT INTO jira_sync_state (id) VALUES (1);
```
(Check the actual work item table name in `V1__schema.sql` before writing; use it in the FK.)

- [ ] **Step 1: Write failing tests** with a Jira client stub (`@MockitoBean JiraClient`):
  - `link` twice on the same key throws `DomainRuleViolation`.
  - `listOpen` excludes linked keys (assert with two issues, one linked).
  - `create` throws `DomainRuleViolation`.
  - `updateStatus("PROJ-1", "Done")` calls `transition` with the id from `transitions` whose target name is `Done`; unknown target name throws `DomainRuleViolation`.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement** the DDL and the adapter. Transition ids are cached per key for 5 minutes (in-memory `ConcurrentHashMap`, bounded).
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** `feat(integration): link-only JiraTicketSystem with SpecLab-side link state`

---

### Task 4: Outbound failures are visible in the audit trail

**Files:**
- Modify: `workflow/application/WorkflowJiraSyncService.java` (method `syncToJira`)
- Test: `workflow/JiraDivergenceTest.java` (outbound part)

**Interfaces:**
- Consumes: `TicketSystem.updateStatus` (Task 3)
- Produces: a `WorkflowEvent` with `eventType = "JIRA_SYNC_FAILED"`, `toStage = toStageId`, `details` JSON `{"ticketKey": "...", "targetStatus": "...", "error": "<message without token>"}`, written in the same transaction as the stage change.

- [ ] **Step 1: Write failing test.** A `TicketSystem` mock throws `JiraUnavailableException` on `updateStatus`; after `syncToJira`, the workflow event list contains one `JIRA_SYNC_FAILED` for that instance. The SpecLab stage stays at the new stage.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement.** Replace the `catch (Exception e) { log.error(...) }` with a failure event. Keep the log line. Do not catch `Error`.
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** `feat(workflow): record Jira sync failures in the audit trail`

---

### Task 5: Single outbound writer

**Files:**
- Modify or delete: `feature/application/TicketStatusSync.java`
- Test: extend the existing outbound test in `workflow/JiraDivergenceTest.java`

**Decision (to confirm with owner before implementing):** two listeners write the same Jira status today: `TicketStatusSync` (on `StageChanged`, uses the feature enum's `jiraStatus()`) and `WorkflowTicketSyncListener` (on `WorkflowStageChanged`, uses the template's `syncJiraStatus`). Recommended: keep `WorkflowTicketSyncListener` as the only writer, since the template is the configured mapping and the workflow engine is the source of truth (spec "Approval unification"). Delete `TicketStatusSync`.

- [ ] **Step 1: Write failing test.** One stage change produces exactly one `updateStatus` call (`verify(ticketSystem, times(1)).updateStatus(...)`).
- [ ] **Step 2: Run, expect FAIL** (two calls today).
- [ ] **Step 3: Implement** the decision: delete `TicketStatusSync`; ensure `StageChanged` still has its other listeners.
- [ ] **Step 4: Run, expect PASS. Run `ModularityTest`.**
- [ ] **Step 5: Commit** `refactor(feature): drop second Jira status writer`

---

### Task 6: Inbound polling with forward-only divergence

**Files:**
- Create: `workflow/application/JiraPollingJob.java`
- Modify: `workflow/application/WorkflowJiraSyncService.java` (method `syncFromJira`)
- Test: `workflow/JiraPollingJobTest.java`, `workflow/JiraDivergenceTest.java` (inbound part)

**Interfaces:**
- Consumes: `JiraClient.searchByJql` (Task 2), `WorkflowJiraSyncService.syncFromJira` (existing)
- Produces: `JiraPollingJob.poll()`, `@Scheduled(fixedDelayString = "${speclab.jira.poll-interval}")`, enabled only when `speclab.jira.enabled=true` (`@ConditionalOnProperty`).

Logic:
- Query: `project = {key} AND updated >= "{last_updated}" ORDER BY updated ASC`, only for keys present in `jira_link`.
- For each issue: call `syncFromJira(key, statusName)`. Transitions that the template does not allow or that map ambiguously are recorded as divergence (Task 6 changes `syncFromJira` to record a `JIRA_DIVERGENCE` event instead of returning `false` silently). Event `details`: `{"ticketKey", "jiraStatus", "currentStage", "candidateStages"}`.
- Cursor: `jira_sync_state.last_updated` is set to the max `updated` only after the whole batch finished. A failure mid-batch leaves the cursor unchanged.
- Backoff: on `JiraUnavailableException` or HTTP 429, the next run is skipped and the delay doubles up to 5 minutes; a `JIRA_POLL_FAILED` event is written once per failing streak.

- [ ] **Step 1: Write failing tests:**
  - A manual transition to a mapped status moves the workflow (`transitioned == true`).
  - A transition to an unmapped status writes `JIRA_DIVERGENCE` and does not change the stage.
  - Two stages with the same `syncJiraStatus` write `JIRA_DIVERGENCE` with both candidates.
  - A poll where `searchByJql` throws keeps `last_updated` unchanged.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement** the job and the divergence recording.
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** `feat(workflow): poll Jira for linked tickets with forward-only divergence`

---

### Task 7: HMAC on the inbound endpoint

**Files:**
- Modify: `workflow/api/WorkflowController.java` (endpoint `POST /api/workflows/jira/sync`)
- Create: `workflow/api/JiraWebhookSignature.java`
- Test: `workflow/api/JiraWebhookSignatureTest.java`

Spec 6.2 requires the inbound endpoint to check an HMAC-SHA256 signature from env (`SPECLAB_JIRA_WEBHOOK_SECRET`). Today it is only session-protected. Keep the session check and add the signature check when the secret is configured. Without a secret, the endpoint stays off (`404`) when `speclab.jira.enabled=false`.

- [ ] **Step 1: Write failing tests:** valid signature header `X-SpecLab-Signature: sha256=<hex>` over the raw body passes; wrong or missing signature returns `401` ProblemDetail; with Jira disabled the endpoint returns `404`.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement** with `MessageDigest.isEqual` for the comparison. Read the raw body once (no double-read of the stream).
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** `feat(workflow): require HMAC signature on inbound Jira sync`

---

### Task 8: Operations and sandbox verification

**Files:**
- Modify: `docs/08-operations.md` (new section "Jira-Anbindung"), `README.md` (one line linking the section)

- [ ] **Step 1: Document** the env variables (`SPECLAB_JIRA_ENABLED`, `_BASE_URL`, `_EMAIL`, `_API_TOKEN`, `_PROJECT_KEY`, `_POLL_INTERVAL`, `SPECLAB_JIRA_WEBHOOK_SECRET`), the link-only scope, and the divergence and failure events.
- [ ] **Step 2: Run the full backend suite**: `./mvnw clean test`. Expected: all green, count reported.
- [ ] **Step 3: Sandbox check (owner-run, needs the fresh token):** start with `SPECLAB_JIRA_ENABLED=true`, link one sandbox ticket, change its stage in SpecLab, confirm the status on the sandbox ticket within `poll-interval`; change the status in Jira, confirm the stage in SpecLab or a divergence event. Kill network or revoke the token, confirm a `JIRA_SYNC_FAILED` or `JIRA_POLL_FAILED` event is visible.
- [ ] **Step 4: Commit** `docs(ops): document Jira integration and sandbox verification`

---

## Acceptance (spec 6.3 D)

- Status change in SpecLab appears on the sandbox ticket within the poll interval (Task 8, step 3).
- Manual Jira transition is picked up and shown in SpecLab (Task 6 and Task 8).
- Token or network failure yields a visible degraded state, no silent failure (Task 4, Task 6, Task 8).
- Owner revokes the leaked Atlassian token before any sandbox run (spec section 8). This is an owner action, not part of the plan.
