# API Reference

## Overview

SpecLab provides a RESTful API documented via OpenAPI 3.0. The API is auto-documented in Swagger UI.

**Base URL**: `http://localhost:8080`

**Documentation**:
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI Schema: `http://localhost:8080/v3/api-docs`
- ReDoc (alternative): `http://localhost:8080/v3/api-docs.yaml`

## Authentication

Currently, SpecLab does **not require authentication**. In production, add:
- OAuth2 / JWT tokens
- API key headers
- Spring Security configuration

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

Returns the current logged-in persona (implementation-dependent).

---

### Feature / Work Item API

#### List Work Items
```http
GET /api/features
```

**Query Parameters**:
- `stage` (optional) — Filter by stage: SPECIFICATION, DEVELOPMENT, QA, RELEASE, ACCEPTANCE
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

**Path Parameters**:
- `workItemId` — Work item to start workshop for

**Response**:
```json
{
    "id": "550e8400-e29b-41d4-a716-446655440002",
    "workItemId": "550e8400-e29b-41d4-a716-446655440000",
    "mode": "FULL",
    "step": "CHALLENGE_AREAS",
    "status": "ACTIVE",
    "startedAt": "2024-09-26T12:00:00Z"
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

**Response**:
```json
{
    "id": "550e8400-e29b-41d4-a716-446655440003",
    "sessionId": "550e8400-e29b-41d4-a716-446655440002",
    "sender": "USER",
    "content": "We need to handle concurrent users",
    "createdAt": "2024-09-26T12:05:00Z"
}
```

#### Get Workshop Messages
```http
GET /api/workshop/{sessionId}/messages
```

**Query Parameters**:
- `step` (optional) — Filter by step
- `limit` (optional) — Max messages (default 50)

---

### Review API

#### List Reviews
```http
GET /api/reviews
```

**Query Parameters**:
- `specVersionId` (optional) — Filter by spec version
- `status` (optional) — Filter by status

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

### Approval API

#### Get Approval Gates
```http
GET /api/approvals/{specVersionId}
```

**Response**:
```json
{
    "specVersionId": "550e8400-e29b-41d4-a716-446655440001",
    "gates": [
        {
            "gateId": "GATE_1",
            "name": "Requirements Review",
            "requiredRole": "RE",
            "status": "APPROVED",
            "decisions": [...]
        }
    ],
    "allGatesPassed": true
}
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

### Release API

#### List Releases
```http
GET /api/releases
```

**Query Parameters**:
- `status` (optional) — PLANNING, IN_PROGRESS, COMPLETED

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

**Response**: Kanban board grouped by stage.

```json
{
    "stages": [
        {
            "stage": "SPECIFICATION",
            "items": [...]
        },
        {
            "stage": "DEVELOPMENT",
            "items": [...]
        }
    ]
}
```

#### Get Timeline
```http
GET /api/overview/timeline
```

**Response**: Timeline of items with dates.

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

**Response**:
```json
{
    "status": "success",
    "message": "Demo data reset successfully",
    "recordsLoaded": 42
}
```

---

## Error Responses

All error responses follow this format:

```json
{
    "timestamp": "2024-09-26T12:00:00Z",
    "status": 404,
    "error": "Not Found",
    "message": "Work item PROJ-999 not found",
    "path": "/api/features/550e8400-..."
}
```

### Common Status Codes

| Code | Meaning |
|------|---------|
| 200 | OK — Request succeeded |
| 201 | Created — Resource created |
| 204 | No Content — Success with no body |
| 400 | Bad Request — Invalid input |
| 404 | Not Found — Resource doesn't exist |
| 409 | Conflict — Version mismatch (optimistic locking) |
| 500 | Server Error — Internal error |

### Specific Errors

| Error | Status | Meaning |
|-------|--------|---------|
| `NotFoundException` | 404 | Resource not found |
| `DomainRuleViolation` | 400 | Business rule violated |
| `AiUnavailableException` | 503 | AI service not available |
| Version mismatch | 409 | Optimistic locking conflict |

---

## Rate Limiting

Currently, SpecLab has **no rate limiting**. In production, add:
- Per-user limits
- Per-endpoint limits
- Burst allowances

---

## Pagination

List endpoints support pagination:

**Query Parameters**:
- `page` — 0-based page number (default: 0)
- `size` — Items per page (default: 20, max: 100)
- `sort` — Sort field and direction (e.g., `sort=createdAt,desc`)

**Response**:
```json
{
    "content": [...],
    "pageable": {
        "pageNumber": 0,
        "pageSize": 20,
        "totalElements": 150,
        "totalPages": 8
    }
}
```

---

## Filtering

List endpoints support common filters:

```http
GET /api/features?stage=DEVELOPMENT&priority=HIGH&sort=createdAt,desc
```

**Available filters vary by endpoint** — check Swagger UI for specifics.

---

## Sorting

Sort by field name with direction:

```http
GET /api/features?sort=createdAt,desc
GET /api/specs?sort=status,asc&sort=versionNo,desc
```

---

## Generated OpenAPI Client

The frontend uses OpenAPI TypeScript code generation for type-safe API calls:

```bash
npm run api:gen  # Regenerate after backend changes
```

**Generated file**: `frontend/src/api/schema.d.ts`

**Usage**:
```typescript
import { createClient } from 'openapi-fetch';
import type { paths } from '@/api/schema';

const client = createClient<paths>({ baseUrl: 'http://localhost:8080' });

// Type-safe request and response
const { data, error } = await client.GET('/api/personas/{id}', {
    params: { path: { id: 'lena' } }
});
```

---

## Webhooks (Future)

Planned for future releases:
- Spec status changed
- Approval gate passed
- Release completed
- Work item transitioned

---

## Versioning

Currently, the API is **unversioned** (v1 by default).

**Future versioning strategy**:
- URL path: `/api/v1/`, `/api/v2/`
- Header: `Accept: application/vnd.speclab.v2+json`

---

## Authentication (Future)

Planned security improvements:
- OAuth2 integration
- JWT tokens
- Role-based access control (RBAC)
- API key management

---

Next: See **[Roadmap](./07-roadmap.md)** for planned features and improvements.
