# Stufe 4 Welle 1 — Audit-Trail, Compliance-Export & Retention Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Establish enterprise-grade tamper-evident audit logging, compliance trace reports for releases/work items, and privacy-compliant retention & pseudonymization routines in SpecLab.

**Architecture:**
- **Tamper-Evident Audit Log (`audit` module)**:
  - Table `audit_log`: immutable append-only ledger with `seq`, `occurred_at`, `actor_account_id`, `actor_kind`, `project_id`, `action`, `target_type`, `target_id`, `details` (canonical JSON), `prev_hash`, `hash`.
  - Cryptographic Hash Chaining: `hash = SHA-256(prev_hash || canonical_json(entry))`. Genesis hash is `0000000000000000000000000000000000000000000000000000000000000000`.
  - Verification Routine: recalculates hashes sequentially and pinpoints any tampered row (`firstCorruptedSeq`).
- **Audit Event Sources & Interceptors**:
  - Auth: Login successes and failures, local login rejections.
  - Projects & RBAC: Project creation, membership changes, group mapping changes.
  - API Tokens: Token issuance and revocation.
  - Workflow Gates: Approvals and rejections (capturing project, approver, decision).
- **Compliance Trace Report**:
  - Aggregates the full provenance chain of a work item: Ticket details -> Workshop decisions -> Spec versions & diffs -> Gate approvals (person, role, timestamp) -> Release status.
  - Explicit gap highlighting (e.g. "Gate passed without required QA role", "Unapproved spec").
  - Includes current audit log head hash (`auditHeadHash`) at the moment of report generation.
  - Machine-readable (JSON) and exportable (CSV).
- **Retention & Privacy Engine**:
  - `RetentionService` with scheduled execution.
  - Prunes prompt and answer texts in `llm_call` older than configured retention period (default 90 days), preserving audit metadata (model, tokens, latency, status).
  - Persona pseudonymization for deactivated / departed employees ("Ehemalige Person #<hash>").
  - Audit logging of retention executions recording the count of pruned records.
- **Access Control & Roles**:
  - Role `AUDITOR` / `ADMIN`: Access to `/api/audit`, verification, and compliance trace exports.
  - Read-only audit access; strictly prohibits altering or deleting log entries.

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring Security 7, Spring Modulith, PostgreSQL 17, Flyway 11, React 19, TypeScript, Tailwind CSS, Lucide icons, Vitest.

**Spec Reference:** `docs/superpowers/specs/2026-10-17-speclab-stufe4-audit-compliance-design.md`.

---

## Global Constraints

- **Single Branch & Clean Commits:** All work is done on branch `feature/stufe4-welle1-audit-trail-retention`.
- **Modulith Boundaries:** `audit` module receives application events or Spring service calls. No circular dependencies.
- **Append-Only & Immutability:** No JPA `UPDATE` or `DELETE` methods exposed for `AuditLogEntry`. Database level grants can restrict update/delete.
- **No PII in Hash Chain Details:** Detailed payloads in the audit log must contain references and IDs, never raw user passwords, tokens, or PII free texts.
- **Fail-Safe Tamper Detection:** A tamper detection test must manipulate a row in Postgres directly via JDBC and assert that the verification endpoint detects the corruption and reports the exact sequence number.
- **Zero Test Regressions:** All 429 existing backend tests and 141 frontend tests must continue to pass green.

---

## Review Focus

1. **Hash Chaining Accuracy:** Canonical JSON ordering and deterministic hashing across platforms (Windows / Linux).
2. **Concurrency & Sequence Monotonicity:** Concurrent events must not generate duplicate sequence numbers or broken `prev_hash` pointers (use transactional lock or sequence).
3. **Trace Report Completeness:** Work items with missing steps clearly indicate gaps rather than omitting information.
4. **Retention Safety:** LLM call metadata is preserved when cleaning up prompts/responses. Audit log entries are never deleted by retention.

---

## Tasks

### Task 1: Database Migration `V11__audit_log.sql` & Domain Entity
- [x] Create `backend/src/main/resources/db/migration/V11__audit_log.sql`:
  - Table `audit_log`:
    - `seq` BIGSERIAL PRIMARY KEY
    - `id` UUID NOT NULL UNIQUE
    - `occurred_at` TIMESTAMPTZ NOT NULL DEFAULT now()
    - `actor_account_id` VARCHAR(64) NOT NULL
    - `actor_kind` VARCHAR(32) NOT NULL (`USER`, `TOKEN`, `SYSTEM`, `INTEGRATION`)
    - `project_id` UUID REFERENCES project(id)
    - `action` VARCHAR(64) NOT NULL
    - `target_type` VARCHAR(64) NOT NULL
    - `target_id` VARCHAR(128) NOT NULL
    - `details` JSONB NOT NULL DEFAULT '{}'::jsonb
    - `prev_hash` VARCHAR(64) NOT NULL
    - `hash` VARCHAR(64) NOT NULL
  - Indexes: `idx_audit_log_occurred_at`, `idx_audit_log_project_id`, `idx_audit_log_action`.
- [x] Create package `de.acme.speclab.audit.domain` with `AuditLogEntry`, `ActorKind` enum, and JPA entity.
- [x] Create repository `AuditLogRepository` in `de.acme.speclab.audit.infrastructure`:
  - `Optional<AuditLogEntry> findTopByOrderBySeqDesc();`
  - `Page<AuditLogEntry> findAllByOrderBySeqDesc(Pageable pageable);`
  - `Page<AuditLogEntry> findByProjectIdOrderBySeqDesc(UUID projectId, Pageable pageable);`
  - Stream/List queries for full verification.
- [x] Write repository test `AuditLogRepositoryTest`.

### Task 2: Hash-Chaining Engine & `AuditLogService`
- [x] Implement canonical JSON serialiser and SHA-256 hasher in `de.acme.speclab.audit.application.AuditHasher`:
  - Genesis hash: 64 zeros (`0000000000000000000000000000000000000000000000000000000000000000`).
  - Canonical format: `seq|occurred_at|actor_account_id|actor_kind|project_id|action|target_type|target_id|details`.
- [x] Implement `AuditLogService`:
  - `AuditLogEntry recordEvent(String actorAccountId, ActorKind actorKind, UUID projectId, String action, String targetType, String targetId, Map<String, Object> details)` with synchronized / lock protection to maintain chain integrity.
  - `AuditVerificationResult verifyChain()`: checks every entry from seq 1 to head; returns valid/invalid, total verified, first corrupted seq, head hash.
  - `Page<AuditLogEntry> findEntries(UUID projectId, String action, Pageable pageable)`.
- [x] Unit & Integration tests in `AuditLogServiceTest`:
  - Test recording multiple events sequentially.
  - Test verification on valid chain.
  - Test direct database tampering via `JdbcTemplate.update` and assert `verifyChain()` identifies the exact tampered row.

### Task 3: Instrumenting System Events
- [x] Implement Spring application event listeners / interceptors to automatically record audit events:
  - **Auth**: `AUTH_LOGIN_SUCCESS`, `AUTH_LOGIN_FAILURE` (capturing username and source).
  - **Projects**: `PROJECT_CREATED`, `PROJECT_MEMBER_ADDED`, `PROJECT_MEMBER_REMOVED`, `PROJECT_MAPPING_UPDATED`.
  - **Tokens**: `API_TOKEN_CREATED`, `API_TOKEN_REVOKED`.
  - **Workflows & Approvals**: `WORKFLOW_GATE_APPROVED`, `WORKFLOW_GATE_REJECTED`.
- [x] Verify event logging in `AuditEventIntegrationTest`.

### Task 4: Compliance Trace Report Engine
- [x] Create `de.acme.speclab.audit.application.ComplianceTraceService`:
  - `WorkItemTraceView generateTrace(String workItemKey)`:
    - WorkItem summary & project key.
    - Workshop question/answers and decisions.
    - Spec versions history with author, version number, timestamps.
    - Approvals history with approver persona, effective project role, decision, timestamp.
    - Release status and linked Jira / external keys.
    - Gap detection: flags missing requirements, missing approvals, role violations.
    - Header watermark: `auditHeadHash` at the moment of report generation.
- [x] Implement CSV export for compliance:
  - Generate RFC 4180 compliant CSV stream of audit log entries or trace history.
- [x] Unit and integration tests in `ComplianceTraceServiceTest`.

### Task 5: Retention & Privacy Engine (`RetentionService`)
- [x] Create `de.acme.speclab.audit.application.RetentionProperties`:
  - `speclab.retention.prompt-days` (default 90).
  - `speclab.retention.pseudonymization-enabled` (default true).
- [x] Create `RetentionService`:
  - `RetentionResult pruneOldLlmPrompts(int days)`:
    - Finds `llm_call` older than N days.
    - Sets prompt/response content to `[PURGED BY RETENTION POLICY]`, keeping metadata intact.
    - Records audit log event `RETENTION_PRUNED_LLM_CALLS` with count.
  - `RetentionResult pseudonymizeDepartedPersonas()`:
    - Anonymizes deactivated user names to "Ehemalige Person #<id_hash>".
    - Preserves audit log hash chain.
- [x] Unit and integration tests in `RetentionServiceTest`.

### Task 6: Audit & Compliance REST Controllers
- [x] Implement `AuditController` (`/api/audit`):
  - `GET /api/audit`: paginated audit entries (requires `ADMIN` or `AUDITOR`).
  - `POST /api/audit/verify`: runs integrity verification, returns status, verified count, head hash, corrupted seq if any.
  - `GET /api/audit/export/csv`: streams CSV of audit logs.
- [x] Implement trace endpoint in `ComplianceTraceController` (`/api/compliance`):
  - `GET /api/compliance/trace/{key}`: returns complete `WorkItemTraceView`.
  - `GET /api/compliance/trace/{key}/export`: downloads trace as formatted text/markdown/json.
- [x] Integration tests in `AuditControllerIntegrationTest`.

### Task 7: Frontend: Audit-Log & Verification UI
- [x] Create API clients in `frontend/src/api/auditApi.ts` and types in `frontend/src/api/types.ts`.
- [x] Create `AuditLogPage.tsx`:
  - Header with "Kette prüfen" button.
  - Visual status banner: Green shield when valid (showing verified count & head hash), Red alert banner if corrupted with link to broken seq.
  - Filter bar: Project dropdown, Action filter, Date range.
  - Table of audit events: Timestamp, Actor, Kind, Action, Target, Details modal.
  - CSV Export download button.
- [x] Add "Audit-Log" link in `Sidebar.tsx` (visible to admins and auditors).
- [x] Component tests in `AuditLogPage.test.tsx`.

### Task 8: Frontend: Compliance Trace View in Work Item
- [x] Update Work Item view with a "Compliance & Trace" tab or drawer:
  - Displays provenance timeline: Jira Ticket -> Workshop -> Spec -> Freigaben -> Release.
  - Displays gap indicators if any stage lacked required verifications.
  - Shows cryptographic head hash watermark with timestamp.
  - One-click copy/download of audit trace summary.
- [x] Component tests in `ComplianceTraceTab.test.tsx`.

### Task 9: Full End-to-End Verification & Documentation
- [x] Run Spring Modulith module verification (`ApplicationModulesTest`).
- [x] Run full backend test suite (`mvnw test`).
- [x] Run full frontend test suite (`npm test`) and build (`npm run build`).
- [x] Verify all acceptance criteria:
  - Tamper detection identifies database tampering.
  - Trace report displays full lifecycle with gaps clearly highlighted.
  - Retention cleans old prompts while preserving audit log integrity.
- [x] Update documentation in `docs/08-operations.md` (audit verification, retention job configuration, compliance export).

### Umsetzungsstand 2026-10-18

- Tasks 1–3: Migration, Audit-Kette, Repository und Ereignisquellen vorhanden; transaktionsweite PostgreSQL-Sperre ergänzt und parallele Schreibzugriffe getestet.
- Task 4: Trace um Workshop-Transkript, Entscheidungen, Review-Freigaben je Version, historische Gate-Rollen und Release-Nachweise erweitert. Neue Spec-Entwürfe erfassen die verantwortliche Persona. Trace-Berichte zeigen Autoren, Inhalts-Hashes und Versionsdiffs; historische Autorenlücken werden ausdrücklich gekennzeichnet.
- Tasks 5–8: Retention-Modul, Pseudonymisierung mit Wartefrist, Audit-/Trace-REST-API, Auditorrolle, Audit-Seite und Compliance-Reiter umgesetzt.
- Task 9: Backend-Gesamtlauf und `verify` mit 447 erfolgreichen Tests, Frontend mit 147 erfolgreichen Tests, Build und Lint (nur bestehende Warnungen). Zwei isolierte Chromium-Smoke-Tests einschließlich CSV-Download und Accessibility-Prüfung erfolgreich; PostgreSQL-Integrationstests decken Berechtigungen, Retention und Manipulation ab. Der Gesamtlauf enthält vier Audit-/Trace-API-Integrationstests einschließlich echtem Workshop-Transkript und zwei Tests für Versionsdiffs.
- Architekturentscheidung: Retention liegt in `de.acme.speclab.retention`, um eine zyklische Abhängigkeit `audit → identity → audit` zu vermeiden. Die Interaktion erfolgt über `AiAudit`, `AccountPrivacy`, `Personas` und `AuditTrail`.
- Weiterführende Funktionen der Gesamt-Spec (externe Hash-Verankerung, PDF, SIEM und vollständige Auskunftsexporte) bleiben außerhalb dieses Welle-1-Umfangs.
