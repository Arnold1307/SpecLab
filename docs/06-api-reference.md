# API Reference

## Overview

SpecLab provides a RESTful API documented via OpenAPI 3.0. The API is auto-documented in Swagger UI.

**Base URL**: `http://localhost:8080` (backend directly). Through the Vite dev server (`:5173`) or Nginx (`:8081`) the same routes are available under `/api`.

**Documentation** (backend run directly; no login needed):
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI Schema: `http://localhost:8080/v3/api-docs` (YAML: `/v3/api-docs.yaml`)

All routes below require a session unless stated otherwise. The acting persona always comes from the session; no endpoint accepts a `personaId` for the actor.

## Authentication

SpecLab uses cookie-based sessions (Spring Security). Every `/api/**` route except the auth endpoints below
answers `401` without a session. The active persona is derived from the logged-in account; clients cannot select it.

**Flow**
1. `GET /api/auth/status` (public) — returns `{ "accountsExist": boolean }` and sets the `XSRF-TOKEN` cookie.
2. `POST /api/auth/login` (public) — body `{ "username", "password" }`. Returns `{ "personaId", "username", "admin" }`
   and a session cookie; a fresh `XSRF-TOKEN` cookie is issued. Failure is always `401` (no account enumeration).
3. `GET /api/auth/me` — current session as `{ "personaId", "username", "admin" }`, or `401` when not signed in.
4. `POST /api/auth/logout` — ends the session, `204`.
5. `POST /api/auth/password` — body `{ "currentPassword", "newPassword" }`, `204`; ends the account's other sessions.

**CSRF**: for unsafe methods (`POST`, `PUT`, `PATCH`, `DELETE`) send the value of the `XSRF-TOKEN` cookie in the
`X-XSRF-TOKEN` header. Without it the request is rejected with `403`.

**Admin endpoints** (admin accounts only, otherwise `403`):
- `GET /api/admin/users` — list accounts
- `POST /api/admin/users` — create an account `{ "username", "password", "personaId", "admin" }`
- `PATCH /api/admin/users/{id}` — enable or disable an account `{ "enabled": boolean }`
  (disabling ends its sessions; you cannot disable yourself or the last enabled admin, `409`)

### Lodestar event import

`POST /api/integrations/lodestar/events` accepts an `sdlc-event/v1` envelope with a Bearer API token. The token must have scope `idea:import`, be assigned to a project, and its creator must have the `PO` role in that project. Create one through **API-Tokens** by selecting the project and the Lodestar import scope.

- `idea.accepted` creates a DRAFT work item and initial spec in one database transaction. Delivery is deduplicated by `event_id`; an `idea_ref` can be imported only once.
- `idea.rejected` is recorded and acknowledged without creating a work item.
- The response is `{ "receipt": { "event_id", "receiver", "status", "reason?", "received_at" } }`. Repeated deliveries return `duplicate`; invalid events and conflicting references return `rejected`.
- Configure Lodestar's `LODESTAR_HANDOFF_ENABLED=true`, `LODESTAR_HANDOFF_URL` as the reachable full path `/api/integrations/lodestar/events`, and `LODESTAR_HANDOFF_TOKEN` from a secret store. The token must be project-bound and its creator must have the PO role in that project. Never put the token in source control or a committed Compose file.
- The payload schemas are preliminary. Consumer CI validates the complete `sdlc-event/v1` envelope and payloads against pinned snapshots under `contracts/lodestar/`; update those snapshots and their documented source commit when the shared contract changes. This schema check does not exercise live delivery; an end-to-end deployment still needs a reachable URL and configured secret.

## Core Endpoints

Long-running AI calls (spec generation, workshop questions) answer as **Server-Sent Events** (`text/event-stream`): status events while working, then the result.

### Persona API

| Method & Path | Description |
|---|---|
| `GET /api/personas` | All personas (`id`, `name`, `role`, `avatarColor`) |
| `GET /api/persona-check` | Persona of the logged-in account |

### Tickets & Work Items

| Method & Path | Description |
|---|---|
| `GET /api/tickets/open?type=&priority=&q=` | Open tickets from the ticket system (currently local tables), filterable |
| `GET /api/tickets/{key}` | Ticket with an optional wiki hint |
| `POST /api/tickets` | Create a ticket `{ "title", "type": "Story\|Task\|Bug\|Epic", "priority": "HIGH\|MEDIUM\|LOW", "description" }` → `201` |
| `GET /api/work-items` | All work items |
| `GET /api/work-items/{key}` | One work item by ticket key |
| `POST /api/work-items/from-ticket` | Create a work item from a ticket `{ "ticketKey" }` → `201` |
| `PATCH /api/work-items/{key}/stage` | Move to a stage `{ "stage", "reason" }` (stage rules apply, `409` on violation) |
| `GET /api/work-items/{key}/timeline` | Timeline of a work item |

**Stages**: `DRAFT`, `APPROVAL`, `APPROVED`, `IMPLEMENTATION`, `IN_DEMO`, `DEMO_DONE`, `DEV_TEST`, `STAGING`, `IN_ACCEPTANCE`, `ACCEPTED`, `PRODUCTION`, `RELEASED`, `ARCHIVED`.

### Workshop API

| Method & Path | Description |
|---|---|
| `POST /api/work-items/{key}/workshop` | Start (or resume) the workshop for a work item |
| `GET /api/workshops/{id}` | Workshop session with messages and decisions |
| `POST /api/workshops/{id}/next` | Next AI question (SSE) |
| `POST /api/workshops/{id}/answers` | Answer a question `{ "questionId", "text" }`, then the next question (SSE) |
| `POST /api/workshops/{id}/step` | Change step `{ "step": "UNDERSTAND\|CHALLENGE\|GENERATE\|HANDOVER" }` |
| `PATCH /api/workshops/{id}/decisions/{decisionId}` | Edit a decision `{ "text" }` |
| `POST /api/specs/{specId}/ask-code` | "Ask the code" `{ "question" }` |

### Specification API

| Method & Path | Description |
|---|---|
| `POST /api/work-items/{key}/spec` | Generate a spec draft with AI (SSE) |
| `GET /api/work-items/{key}/spec` | Current spec version of a work item |
| `GET /api/specs/{vid}` | Spec version by id |
| `POST /api/specs/{vid}/scenarios` | Add scenario `{ "requirementId", "title", "given", "when", "then" }` |
| `PUT /api/specs/{vid}/scenarios/{sid}` | Update scenario (same body) |
| `DELETE /api/specs/{vid}/scenarios/{sid}` | Delete scenario |
| `POST /api/specs/{vid}/tasks` | Add task `{ "text" }` |
| `PUT /api/specs/{vid}/tasks/{tid}` | Update task `{ "text", "done" }` |
| `DELETE /api/specs/{vid}/tasks/{tid}` | Delete task |
| `GET /api/specs/{vid}/files` | Affected repository files |
| `GET /api/specs/{vid}/quality` | Quality report (traffic light) |
| `POST /api/specs/{vid}/submit` | Submit for review `{ "confirmWarnings": boolean, "overrideReason": string }`. With open quality findings the call is refused (409) and names the findings; `confirmWarnings: true` with an `overrideReason` of at least 10 characters submits anyway and writes an audit event `SPEC_SUBMITTED_WITH_FINDINGS` with the reason and finding codes. |
| `GET /api/specs/{vid}/compare/{otherVid}` | Structural comparison of two versions of the same work item: old/new purpose and scope wording (`purposeChange`, `scopeChange`), added and removed requirements (matched by key, title as fallback), changed requirement fields (`TITLE`, `TEXT`, `SOURCES`, `DEPENDENCIES`, `SCENARIOS`), old/new wording for changed titles/text (`textChanges`), old/new source lists (`sourcesBefore`, `sourcesAfter`), and added or removed assumptions. A version of another work item answers 404. |
| `GET /api/export/specs/{vid}/factory-spec` | Download Markdown in the shared `factory-spec/v1` format with API token scope `spec:export`; token creator must have DEV or QA role and project export access. Returns `X-Factory-Spec-Hash` (SHA-256). Structural validation failure is `422`; unavailable validator is `503`. |
| `GET /api/export/specs/{vid}/approvals` | Gate-1 approvals of an exportable spec version as JSON, for `releaseproof --approvals`: one entry per approval with `ref` (work item key, the `ref` of the factory-spec), `version`, `by` (persona name) and `at` (ISO-8601 instant). Same access rules as the factory-spec export (token scope `spec:export`, DEV or QA, project access, version `APPROVED` or superseded without rejection); otherwise `404`. Empty list when nobody has approved yet. |
| `GET /api/specs/{vid}/factory-spec` | Session-authenticated browser export of the same Markdown file. Uses the Work Item read access check; API-token requests are rejected with `403` and must use the token route above. |
| `GET /api/projects/{projectId}/search?q=&limit=` | Full-text search (German) over accepted project knowledge and approved specs of one project. Membership of that project is required; results never span projects. Each hit has `type` (`KNOWLEDGE` or `SPEC`), `title`, `snippet` (matches marked `[[` and `]]`), `source`, `versionNo` (specs only) and `rank`. Blank queries return an empty list; `limit` is capped at 50. |

The quality report currently contains nine deterministic checks: `COMPLETENESS`, `TESTABILITY`, `CLARITY`, `COVERAGE`, `OPEN_POINTS`, `EDGE_CASES`, `SOURCES`, `DEPENDENCIES` (a `dependsOn` key that matches no requirement, or a self-reference, is RED and anchored to the requirement) and `ASSUMPTIONS` (blank or under 15 characters is YELLOW). The overall level is the most severe check level. A spec without requirements is `RED`; a spec missing its purpose (`why`) or scope (`what`) is `YELLOW`. Submission requires `confirmWarnings: true` when the overall level is not green.

All spec mutations return the updated spec.

### Review API

| Method & Path | Description |
|---|---|
| `GET /api/specs/{vid}/review` | Review state with comments |
| `POST /api/specs/{vid}/comments` | Comment `{ "anchorType": "REQUIREMENT\|SCENARIO\|GENERAL", "anchorId", "text" }` |
| `PATCH /api/comments/{id}/resolve` | Resolve a comment |

### Approval, Acceptance & Archive

Approvals (Gate 1) run exclusively through the workflow engine (`POST /api/features/{featureId}/workflow/approve`, below).
The former endpoints `POST /api/specs/{vid}/approvals` and `POST /api/specs/{specId}/gate1-approvals` answer `410 Gone`.

| Method & Path | Description |
|---|---|
| `GET /api/specs/{specId}/gate1-approvals` | Gate-1 approvals of a spec (read-only) |
| `GET /api/specs/{specId}/acceptance` | Acceptances (Gate 2) |
| `POST /api/specs/{specId}/acceptance/accept` | Accept `{ "role", "comment" }`. `role` must be `QA` or `RE`, and the caller needs that project role, admins included. |
| `POST /api/specs/{specId}/acceptance/request-retest` | Request a retest `{ "role", "reason" }`. Only during or directly after acceptance, and only by somebody who has already accepted this version. Resets every acceptance of this version; everyone accepts again. |
| `POST /api/specs/{specId}/archive` | Archive with changelog entry `{ "summary" }` |
| `GET /api/specs/{specId}/archive/changelog` | Changelog |

### Workflow Engine API (`WorkflowController`)

All feature-scoped workflow endpoints accept either `/api/features/{featureId}/...` or `/api/work-items/{featureId}/...` where `{featureId}` can be the work item UUID, the workflow instance UUID, or the ticket key (e.g., `PROJ-365`).

#### List Workflow Templates
```http
GET /api/workflows/templates
```

**Response**: List of built-in and custom workflow templates (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`, etc.) with stage definitions.

#### Get Workflow Template
```http
GET /api/workflows/templates/{templateId}
```

**Path Parameters**:
- `templateId` — Template UUID or `templateKey` (e.g., `standard-approval`)

#### Create Custom Workflow Template
```http
POST /api/workflows/templates
Content-Type: application/json

{
    "templateKey": "custom-compliance",
    "name": "Custom Compliance Workflow",
    "version": "1.0",
    "description": "Custom approval stages",
    "stages": [
        {
            "id": "draft",
            "name": "Draft",
            "requiredApprovals": 0,
            "approvers": []
        },
        {
            "id": "review",
            "name": "Compliance Review",
            "requiredApprovals": 1,
            "approvers": ["role:product-owner"]
        }
    ]
}
```

#### Clone Workflow Template
```http
POST /api/workflows/templates/{id}/clone
Content-Type: application/json

{
    "newTemplateKey": "team-fast-track",
    "newName": "Team Fast-Track",
    "version": "1.0"
}
```

#### Get Feature Workflow Status
```http
GET /api/features/{featureId}/workflow
```

**Response**: Current stage, gate status (`gateMet`, `paused`, `requiredApprovals`, `currentApprovals`), stage list with approval decisions, and `nextStageId`.

#### Start / Assign Workflow to Feature
```http
POST /api/features/{featureId}/workflow
Content-Type: application/json

{
    "templateKey": "security-review"
}
```

#### Record Workflow Approval Decision
```http
POST /api/features/{featureId}/workflow/approve
Content-Type: application/json

{
    "decision": "APPROVED",
    "comment": "Fachlich freigegeben"
}
```

**Supported `decision` values**: `APPROVED`, `REJECTED`, `ABSTAIN`.
The decision is recorded for the persona of the session. When `REJECTED`, `comment` is required and the workflow pauses until resubmitted. When `APPROVED` and `requiredApprovals` is reached, the workflow automatically advances to the next stage.

#### Manual Stage Transition
```http
POST /api/features/{featureId}/workflow/transition
Content-Type: application/json

{
    "targetStage": "proposal",
    "force": false
}
```

`force: true` skips an unmet gate. It requires `PROJECT_ADMIN` in the project or an organization admin and is never available to API tokens (`403`).

#### Resubmit Paused Workflow After Rejection
```http
POST /api/features/{featureId}/workflow/resubmit
```

Clears the rejection pause by updating `stageEnteredAt` and appends a `Resubmitted` audit event so fresh approvals can be collected.

#### Get Workflow Audit History
```http
GET /api/features/{featureId}/workflow/history
```

**Response**: Ordered list of `WorkflowEventView` entries (`WorkflowStarted`, `StageChanged`, `ApprovalRecorded`, `Resubmitted`, `Escalated`).

#### List Pending Approvals for Persona
```http
GET /api/workflows/approvals/pending
```

Returns all active workflow instances currently waiting on a stage gate where the persona of the session is an eligible approver and has not yet approved.

#### Get Workflow Board
```http
GET /api/workflows/board?filter=ALL
```

**Query Parameters**:
- `filter` — `ALL` (default), `AWAITING_ME` (relative to the persona of the session), or `BLOCKED`

**Response**: Dynamic stage columns with `BoardCardView` cards and aggregate counts (`total`, `awaitingMe`, `blocked`).

#### Bidirectional Jira Status Sync
```http
POST /api/workflows/jira/sync
Content-Type: application/json

{
    "ticketKey": "PROJ-365",
    "status": "In Review"
}
```

Also available at `POST /api/features/{featureId}/workflow/jira-sync`. Transitions the workflow instance to the first stage whose `syncJiraStatus` matches the incoming Jira status. Requires a session; the ticket data currently lives in the demo ticket system (live Jira: Stufe 3 Phase D).

---

### Release API

| Method & Path | Description |
|---|---|
| `POST /api/items/{itemId}/releases/start-demo` | Start the 3-phase demo simulation for a work item |
| `GET /api/items/{itemId}/releases/demo-status` | Phases of the release (`404` if none) |
| `POST /api/items/{itemId}/releases/release-to-prod` | Release to production |

---

### Overview / Dashboard API

| Method & Path | Description |
|---|---|
| `GET /api/board?filter=ALL` | Kanban board: columns per stage, counts, `lastSync` (real timestamp of the last ticket sync) |
| `GET /api/my-day` | Personal dashboard of the session persona (tasks, stats, recent items) |
| `GET /api/inbox` | Inbox / notifications of the session persona |

---

### Actuator

| Path | Access |
|---|---|
| `/actuator/health/liveness`, `/actuator/health/readiness` | public (blocked by Nginx from outside the container network) |
| `/actuator/health`, `/actuator/info`, `/actuator/metrics` | admin session |

---

## Error Responses

All error responses follow RFC 7807 Problem Details / standard JSON error format:

### Common Status Codes

| Code | Meaning |
|------|---------|
| 200 | OK — Request succeeded |
| 201 | Created — Resource created |
| 204 | No Content — Success with no body |
| 400 | Bad Request — Invalid input |
| 401 | Unauthorized — No session (ProblemDetail "Nicht angemeldet") |
| 403 | Forbidden — Missing CSRF header or missing admin role |
| 404 | Not Found — Resource doesn't exist |
| 409 | Conflict — Version mismatch or domain rule violation |
| 410 | Gone — Replaced endpoint (legacy approval routes) |
| 422 | Unprocessable Entity — Validation error |
| 500 | Server Error — Internal error |

### Specific Errors

| Error | Status | Meaning |
|-------|--------|---------|
| `NotFoundException` | 404 | Resource not found |
| `DomainRuleViolation` | 400 / 409 | Business rule violated (e.g., unmet approval gate) |
| `AiUnavailableException` | 503 | AI service not available |
| Version mismatch | 409 | Optimistic locking conflict |

---

## Generated OpenAPI Client

The frontend uses OpenAPI TypeScript code generation for type-safe API calls:

```bash
npm run api:gen  # Regenerate after backend changes
```

**Generated file**: `frontend/src/api/schema.d.ts`

---

Next: See **[Roadmap](./07-roadmap.md)** for planned features and improvements.
