# API Reference

## Overview

SpecLab provides a RESTful API documented via OpenAPI 3.0. The API is auto-documented in Swagger UI.

**Base URL**: `http://localhost:8080`

**Documentation**:
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI Schema: `http://localhost:8080/v3/api-docs`
- ReDoc (alternative): `http://localhost:8080/v3/api-docs.yaml`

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

`POST /api/demo/reset` exists only in the `demo` profile (`404` elsewhere) and requires an admin.

## Core Endpoints

### Persona API

#### List Personas
```http
GET /api/personas
```

**Query Parameters**:
- `role` (optional) — Filter by role: RE, DEV, QA, PO

**Response**:
```json
{
    "content": [
        {
            "id": "lena",
            "name": "Lena Müller",
            "role": "RE",
            "avatarColor": "#FF5733"
        }
    ]
}
```

#### Get Persona
```http
GET /api/personas/{id}
```

**Path Parameters**:
- `id` — Persona identifier (e.g., "lena")

**Response**:
```json
{
    "id": "lena",
    "name": "Lena Müller",
    "role": "RE",
    "avatarColor": "#FF5733"
}
```

#### Get Current Persona
```http
GET /api/personas/current
```

Returns the persona of the logged-in account (taken from the session).

---

### Feature / Work Item API

#### List Work Items
```http
GET /api/features
```

**Query Parameters**:
- `stage` (optional) — Filter by stage: DRAFT, APPROVAL, IMPLEMENTATION, ACCEPTANCE, RELEASED
- `status` (optional) — Filter by status
- `priority` (optional) — Filter by priority: HIGH, MEDIUM, LOW
- `page` (optional) — Page number (0-based)
- `size` (optional) — Page size (default 20)

**Response**:
```json
{
    "content": [
        {
            "id": "550e8400-e29b-41d4-a716-446655440000",
            "key": "PROJ-347",
            "type": "FEATURE",
            "title": "User Authentication",
            "stage": "DEVELOPMENT",
            "priority": "HIGH",
            "createdBy": "lena",
            "createdAt": "2024-09-26T10:30:00Z"
        }
    ],
    "totalElements": 42,
    "totalPages": 3
}
```

#### Get Work Item
```http
GET /api/features/{id}
```

**Response**: Detailed work item with all fields.

#### Create Work Item
```http
POST /api/features
Content-Type: application/json

{
    "key": "PROJ-348",
    "type": "FEATURE",
    "category": "FEATURE",
    "priority": "MEDIUM",
    "title": "Notification System",
    "description": "Send real-time notifications to users",
    "origin": "MANUAL"
}
```

#### Update Work Item
```http
PATCH /api/features/{id}
Content-Type: application/json

{
    "title": "Notification System (Updated)",
    "stage": "QA"
}
```

#### Archive Work Item
```http
POST /api/features/{id}/archive
```

---

### Specification API

#### List Specifications
```http
GET /api/specs
```

**Query Parameters**:
- `workItemId` (optional) — Filter by work item
- `status` (optional) — Filter by status: DRAFT, IN_REVIEW, APPROVED, ARCHIVED
- `page`, `size` — Pagination

**Response**:
```json
{
    "content": [
        {
            "id": "550e8400-e29b-41d4-a716-446655440001",
            "workItemId": "550e8400-e29b-41d4-a716-446655440000",
            "versionNo": 1,
            "status": "APPROVED",
            "createdAt": "2024-09-26T11:00:00Z"
        }
    ]
}
```

#### Get Specification
```http
GET /api/specs/{id}
```

**Response**:
```json
{
    "id": "550e8400-e29b-41d4-a716-446655440001",
    "workItemId": "550e8400-e29b-41d4-a716-446655440000",
    "versionNo": 1,
    "status": "APPROVED",
    "why": "Improve user experience with real-time notifications",
    "what": "System should send notifications within 1 second of event",
    "designMd": "# Architecture\n## Components\n...",
    "requirements": [
        {
            "id": "...",
            "capability": "Real-time delivery",
            "title": "Messages delivered within 1 second",
            "text": "When a notification is triggered..."
        }
    ]
}
```

#### Create Specification
```http
POST /api/specs
Content-Type: application/json

{
    "workItemId": "550e8400-e29b-41d4-a716-446655440000",
    "why": "Improve user experience",
    "what": "Build notification system"
}
```

---

### Workshop API

#### Start Workshop
```http
POST /api/workshop/{workItemId}/start
Content-Type: application/json

{
    "mode": "FULL"
}
```

#### Get Workshop Session
```http
GET /api/workshop/{sessionId}
```

#### Send Workshop Message
```http
POST /api/workshop/{sessionId}/message
Content-Type: application/json

{
    "personaId": "tom",
    "content": "We need to handle concurrent users"
}
```

#### Get Workshop Messages
```http
GET /api/workshop/{sessionId}/messages
```

---

### Review API

#### List Reviews
```http
GET /api/reviews
```

#### Submit Review
```http
POST /api/reviews
Content-Type: application/json

{
    "specVersionId": "550e8400-e29b-41d4-a716-446655440001",
    "verdict": "APPROVED",
    "comment": "Looks good, ready to proceed"
}
```

#### Add Review Comment
```http
POST /api/reviews/{reviewId}/comments
Content-Type: application/json

{
    "anchorType": "REQUIREMENT",
    "anchorId": "550e8400-e29b-41d4-a716-446655440004",
    "text": "Need clarification on performance requirements"
}
```

---

### Approval API (Gate 1)

#### Get Approval Gates
```http
GET /api/approvals/{specVersionId}
```

#### Approve at Gate
```http
POST /api/approvals/{specVersionId}/{gateId}
Content-Type: application/json

{
    "verdict": "APPROVED",
    "comment": "Requirements are clear and complete"
}
```

---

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
    "personaId": "paul",
    "decision": "APPROVED",
    "comment": "Fachlich freigegeben"
}
```

**Supported `decision` values**: `APPROVED`, `REJECTED`, `ABSTAIN`.
When `REJECTED`, `comment` is required and the workflow pauses until resubmitted. When `APPROVED` and `requiredApprovals` is reached, the workflow automatically advances to the next stage.

#### Manual Stage Transition
```http
POST /api/features/{featureId}/workflow/transition
Content-Type: application/json

{
    "targetStage": "proposal",
    "force": false
}
```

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
GET /api/workflows/approvals/pending?personaId=paul
```

Returns all active workflow instances currently waiting on a stage gate where the given persona (or the persona of the session) is an eligible approver and has not yet approved.

#### Get Workflow Board
```http
GET /api/workflows/board?filter=ALL&personaId=paul
```

**Query Parameters**:
- `filter` — `ALL` (default), `AWAITING_ME`, or `BLOCKED`
- `personaId` (optional) — Persona identifier (defaults to current persona)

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

Also available at `POST /api/features/{featureId}/workflow/jira-sync`. Transitions the workflow instance to the first stage whose `syncJiraStatus` matches the incoming Jira status.

---

### Release API

#### List Releases
```http
GET /api/releases
```

#### Create Release
```http
POST /api/releases
Content-Type: application/json

{
    "name": "v2.0.0",
    "description": "Major feature release"
}
```

#### Start Release
```http
POST /api/releases/{releaseId}/start
```

#### Simulate Release Phases
```http
POST /api/releases/{releaseId}/simulate
```

Auto-progresses release through phases (demo mode).

---

### Overview/Dashboard API

#### Get Board
```http
GET /api/overview/board
```

#### Get Timeline
```http
GET /api/overview/timeline
```

#### Get My Day
```http
GET /api/overview/my-day?personaId=lena
```

**Response**: Personalized dashboard for a user.

---

### Demo API

#### Reset Demo Data
```http
POST /api/demo/reset
```

**Purpose**: Reset database and populate with demo data.

**Warning**: Destructive operation! Deletes all data and reloads demo fixtures.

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
| 404 | Not Found — Resource doesn't exist |
| 409 | Conflict — Version mismatch or domain rule violation |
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
