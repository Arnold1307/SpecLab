# Architecture

## System Overview

SpecLab uses a **modular monolithic architecture** with clear separation of concerns. The application is organized around business capabilities (modules) rather than technical layers.

```
┌──────────────────────────────────────────────┐
│         Frontend (React + TypeScript)        │
│  Pages, Components, Hooks, OpenAPI Client  │
└──────────────────┬───────────────────────────┘
                   │ REST/JSON
┌──────────────────▼───────────────────────────┐
│      Backend (Spring Boot + Modulith)       │
│                                              │
│  Module 1    Module 2    Module 3  ...      │
│  ┌─────┐    ┌─────┐     ┌─────┐            │
│  │API  │    │API  │     │API  │ (REST)    │
│  ├─────┤    ├─────┤     ├─────┤            │
│  │App  │    │App  │     │App  │ (Services)│
│  ├─────┤    ├─────┤     ├─────┤            │
│  │Domain   Domain      Domain  (Entities) │
│  ├─────┤    ├─────┤     ├─────┤            │
│  │Infra│    │Infra│     │Infra│ (Repos)   │
│  └─────┘    └─────┘     └─────┘            │
│       ▲          ▲            ▲              │
│       └──────Domain Events────┘             │
└──────────────────┬───────────────────────────┘
                   │ JDBC
┌──────────────────▼───────────────────────────┐
│   PostgreSQL Database (Flyway Migrations)   │
└──────────────────────────────────────────────┘
```

## Architectural Principles

### 1. Spring Modulith

**Purpose**: Enforce module boundaries and prevent unwanted cross-module dependencies.

- **Modules** are defined as top-level packages in `de.acme.speclab.*`
- **Allowed Communication**:
  - Within-module: Direct calls
  - Cross-module: Via domain events using Spring's `ApplicationEventPublisher`
  - Infrastructure: External adapters (database, API calls)
- **Forbidden**: Direct dependency injection across module boundaries
- **Validation**: Run `./backend/mvnw org.springframework.modulith:spring-modulith-maven-plugin:document` to generate module documentation

### 2. Domain-Driven Design (DDD)

Each module follows a 3-layer architecture:

```
Module: persona
├── domain/           # Core business logic
│   ├── Persona.java
│   └── Role.java
├── application/      # Use cases & services
│   └── PersonaService.java
├── infrastructure/   # Data access
│   └── PersonaRepository.java
└── api/             # REST endpoints & DTOs
    ├── PersonaController.java
    ├── PersonaView.java
    └── PersonaFilter.java
```

**Domain Layer** (`domain/`):
- Contains `@Entity` JPA classes and value objects
- Business logic and invariants
- No external dependencies (except JPA annotations)
- Example: `Persona`, `Role`, validation logic

**Application Layer** (`application/`):
- Service classes (`@Service`)
- Use cases and workflows
- Publishes domain events
- Coordinates between domain objects and infrastructure
- Example: `PersonaService` orchestrates persona operations

**Infrastructure Layer** (`infrastructure/`):
- `@Repository` interfaces (extends `JpaRepository`)
- Data access and persistence
- No business logic
- Example: `PersonaRepository`

**API Layer** (`api/`):
- `@RestController` classes
- DTOs for request/response
- OpenAPI documentation via `@Operation`, `@Parameter`
- Input validation
- Example: `PersonaController`, `PersonaView`

### 3. Event-Driven Communication

Modules communicate via domain events to maintain loose coupling:

```java
// In one module: publish an event
ApplicationEventPublisher publisher = ...;
publisher.publishEvent(new SpecApproved(specId, approver));

// In another module: listen to the event
@Component
class SpecListener {
    @EventListener
    void onSpecApproved(SpecApproved event) {
        // React to the approval
    }
}
```

**Key Domain Events**:
- `WorkItemCreated` — New work item created (auto-initializes workflow instance)
- `SpecSubmitted` — Spec moved to review
- `SpecApproved` — Spec approved by gate
- `SpecReleased` — Spec deployed/released to production
- `ChangesRequested` — Reviewer requested modifications
- `StageChanged` — Work item transitioned to new stage
- `DecisionsChanged` — Decisions updated in workshop
- `WorkflowStageChanged` — Workflow instance transitioned to a new stage
- `ApprovalRequired` — Workflow entered a gated stage requiring approvals
- `ApprovalDenied` — Approver rejected a stage gate (pauses workflow)

### 4. Repository Pattern

JPA repositories provide data access with compile-time safety:

```java
@Repository
interface PersonaRepository extends JpaRepository<Persona, String> {
    List<Persona> findByRole(Role role);
}
```

**Benefits**:
- Abstraction over database queries
- Testable with mocked repositories
- Type-safe criteria queries

### 5. Separation of Concerns

```
┌─────────────────────────────────────────┐
│  Controllers (API Layer)                │
│  - Parse requests                       │
│  - Validate input                       │
│  - Call services                        │
│  - Format responses                     │
└────────────────┬────────────────────────┘
                 │
┌────────────────▼────────────────────────┐
│  Services (Application Layer)           │
│  - Implement use cases                  │
│  - Coordinate domain objects            │
│  - Publish events                       │
│  - Handle transactions                  │
└────────────────┬────────────────────────┘
                 │
┌────────────────▼────────────────────────┐
│  Domain Objects (Domain Layer)          │
│  - Core business logic                  │
│  - Validation & invariants              │
│  - Pure domain concerns                 │
└────────────────┬────────────────────────┘
                 │
┌────────────────▼────────────────────────┐
│  Repositories (Infrastructure Layer)    │
│  - Persistence operations               │
│  - Query optimization                   │
│  - Database abstraction                 │
└─────────────────────────────────────────┘
```

## Module Descriptions

### Core Modules

#### `shared`
- Common exceptions: `NotFoundException`, `DomainRuleViolation`, `AiUnavailableException`
- Value objects: `Role` (RE, DEV, QA, PO)
- Domain events: Base events and shared event types (`WorkItemCreated`, `SpecSubmitted`, `SpecApproved`, `SpecReleased`, `ChangesRequested`, `StageChanged`, `DecisionsChanged`)
- Utilities: `JsonListConverter` for JSONB columns
- **Scope**: Used by all other modules

#### `persona`
- **Responsibility**: Team members and their roles
- **Key Entity**: `Persona` (id, name, role, avatar_color)
- **Operations**: List personas, current persona (`CurrentPersona`, resolved from the session), provision a persona for the bootstrap admin
- **Consumers**: All modules needing user context

#### `identity`
- **Responsibility**: Accounts, authentication and sessions
- **Key Entity**: `AppUser` (username, BCrypt password hash, linked `persona_id`, `admin`, `enabled`)
- **Key Classes**: `SecurityConfig` (filter chain, CSRF, 401/403 as ProblemDetail), `AuthController`, `AdminUserController`, `AccountService`, `SessionRevocation`
- **Startup**: `BootstrapAdminRunner` creates the first admin from `SPECLAB_BOOTSTRAP_ADMIN_*` while no account exists
- **Sessions**: Spring Session JDBC (`SPRING_SESSION` tables), cookie `SESSION`, 30 min timeout
- **Dependencies**: Persona

#### `feature`
- **Responsibility**: Work items (features, incidents) and their lifecycle
- **Key Entity**: `WorkItem` (type, category, priority, stage, ticket_status)
- **Stages**: DRAFT → APPROVAL → IMPLEMENTATION → ACCEPTANCE → RELEASED
- **Operations**: Create, update, list, archive work items
- **Dependencies**: Persona (creator), Integration (ticket sync)

#### `workshop`
- **Responsibility**: AI-facilitated specification discovery sessions
- **Key Entities**: `WorkshopSession`, `WorkshopMessage`, `Decision`
- **Modes**: FULL, FOCUSED, QUICK
- **Steps**: CHALLENGE_AREAS → REQUIREMENTS → EDGE_CASES → VERIFICATION
- **AI Integration**: Questions & responses, decision extraction
- **Dependencies**: Feature (session per work item), AI module

#### `spec`
- **Responsibility**: Specification documents and versions
- **Key Entity**: `SpecVersion` (why, what, design_md, requirements)
- **Status**: DRAFT → IN_REVIEW → APPROVED → SUPERSEDED → ARCHIVED
- **Operations**: Create version, update content, track changes
- **Dependencies**: Feature (spec per work item), Workshop (generates spec)

#### `review`
- **Responsibility**: Specification review workflows and feedback
- **Key Entity**: `SpecReview` (reviewer, comments, approval status)
- **Operations**: Submit for review, provide feedback, approve/reject
- **Dependencies**: Spec (reviews specs), Persona (reviewers)

#### `approval`
- **Responsibility**: Gate-1 approval workflows for specs
- **Key Entity**: `Approval` (`gate1_approval` table)
- **Operations**: Check gate status, approve/reject, track RE + DEV decisions
- **Dependencies**: Spec, Persona (approvers)

#### `acceptance`
- **Responsibility**: Gate-2 acceptance testing workflows and test results
- **Key Entity**: `Acceptance`
- **Status**: PENDING → ACCEPTED / RETEST_NEEDED
- **Operations**: Record test results, request retest, mark completion. Gate 2 completes when QA and RE have accepted; a retest resets all acceptances of the version
- **Dependencies**: Feature (tests per work item), Spec, Persona

#### `release`
- **Responsibility**: Gate-3 release management and 3-phase demo simulation
- **Key Entities**: `Release`, `DemoPhase`
- **Phases**: DESIGN_REVIEW → BUILD → DEPLOY (Alpha → Beta → Production)
- **Operations**: Start release, run simulation, track phase transitions
- **Dependencies**: Feature (items in release), Spec, Integration

#### `workflow`
- **Responsibility**: Configurable template-based workflow engine, multi-stage approval gates, timeout escalations, notifications, and Jira status synchronization
- **Key Entities**: `WorkflowTemplate`, `WorkflowInstance`, `WorkflowStage`, `ApprovalDecision`, `WorkflowEvent`
- **Built-in Templates**: `standard-approval`, `fast-track`, `security-review`, `urgent-hotfix` (loaded from `classpath:workflows/*.json`)
- **Key Services**:
  - `TemplateService` — Parses, validates, creates, and clones JSON workflow templates
  - `WorkflowService` — Evaluates stage gates, advances stages, records immutable `WorkflowEvent` audit trail, handles re-submissions
  - `ApprovalService` — Records `APPROVED` / `REJECTED` / `ABSTAIN` decisions, auto-advances when `requiredApprovals` is reached, pauses workflow on rejection
  - `NotificationService` — Dispatches stage entry, reminder (75% timeout), escalation (100% timeout), and rejection notifications
  - `WorkflowTimeoutJob` / `WorkflowTimeoutService` — Hourly scheduled check for approaching and expired stage timeouts
  - `WorkflowJiraSyncService` — Bidirectional stage ↔ Jira status synchronization
- **Dependencies**: Feature, Persona, Integration, Shared events

#### `archive`
- **Responsibility**: Changelog tracking and historical archival of completed work items
- **Key Entity**: `ChangelogEntry`
- **Operations**: Record spec lifecycle changelog entries, search archived items
- **Dependencies**: Feature, Spec

### Support Modules

#### `ai`
- **Responsibility**: LLM integration and AI operations
- **Implementations**: `AnthropicLlmGateway`, `AuditingLlmGateway` (timeout, retry, audit in `llm_call`)
- **Mode**: `AiStatus` is the single source of truth (provider, model, scripted); production startup fails fast without a valid `ANTHROPIC_API_KEY`
- **Key Class**: `LlmBackend` (facade for AI operations)
- **Prompts**: Template-based in `prompts/` directory
- **Timeouts**: Question 30s, spec generation 120s
- **Dependencies**: None (provides services to others)

#### `integration`
- **Responsibility**: External system adapters
- **Adapters**:
  - `TicketSystem` → Jira/Azure DevOps
  - `CodeRepository` → GitLab/GitHub
  - `CodeWiki` → Confluence/GitHub Wiki
- **Operations**: Sync tickets, create/update MRs, publish specifications
- **Current state**: Only local implementations (`LocalTicketAdapter`, `LocalRepoAdapter`, `LocalWikiAdapter`) backed by `local_*` tables; a live Jira Cloud adapter switchable by profile is planned (Stufe 3 Phase D)
- **Dependencies**: Feature (interfaces with external systems)

#### `webhook`
- **Responsibility**: Outgoing webhooks for domain events (Stufe 4+, Enterprise)
- **Subscriptions**: `WebhookSubscriptions` (admin API `/api/admin/webhooks`); the secret is generated server-side, encrypted with `SecretCipher` (`SPECLAB_SECRET_KEY`), and shown once at creation
- **Enqueue**: `WebhookEventListener` listens to the shared events (`WorkItemCreated`, `StageChanged`, `SpecSubmitted`, `SpecApproved`, `SpecReleased`, `ChangesRequested`, `DecisionsChanged`); rows go into `webhook_delivery` in the publisher's transaction
- **Delivery**: `WebhookRelay` (scheduled, `FOR UPDATE SKIP LOCKED`) sends `POST` with `X-Speclab-Event`, `X-Speclab-Delivery`, `X-Speclab-Signature: t=<unix>,v1=<HMAC-SHA256 of "t.body">`; 2xx delivered, 4xx (except 429) rejected, 429/5xx/connection errors retried with backoff (30 s doubling, max 1 h, 6 attempts)
- **Security**: https only, no internal addresses (checked on creation and before each send), redirects not followed, timeout 5 s
- **Dependencies**: Shared (events, `SecretCipher`)

#### `overview`
- **Responsibility**: Dashboard and aggregate views
- **Views**:
  - `BoardController` — Kanban board by stage
  - `TimelineController` — Timeline view
  - `MyDayController` — Personalized dashboard
- **Data**: Read-only aggregates of other modules
- **Dependencies**: Feature, Spec, Review, Release

## Data Flow Examples

### Creating a Specification

```
1. User creates WorkItem (feature module)
   └─> WorkItem created with stage DRAFT
   └─> WorkItemCreated event auto-initializes WorkflowInstance (workflow module)

2. User starts Workshop (workshop module)
   └─> WorkshopSession created for WorkItem
   └─> AI generates initial questions

3. Team discusses & answers questions
   └─> WorkshopMessages exchanged
   └─> Decisions tracked

4. Workshop completes
   └─> AI generates complete spec

5. SpecVersion created (spec module)
   └─> Why, What, Design captured
   └─> Requirements extracted from decisions

6. Spec submitted for review
   └─> SpecSubmitted event published
   └─> Review module receives event → Spec status → IN_REVIEW
   └─> Workflow module receives event → Auto-transitions draft → proposal
```

### Template-Based Workflow & Approval Gate Flow

```
1. WorkItem enters gated stage (e.g. 'proposal' in standard-approval)
   └─> WorkflowStageChanged event published
   └─> StageEntryNotificationListener notifies required approvers (role:lead-engineer, role:product-owner)
   └─> WorkflowTicketSyncListener updates Jira ticket status

2. Approvers submit decisions via /api/features/{id}/workflow/approve
   └─> ApprovalDecision persisted in workflow_approvals
   └─> WorkflowEvent ('ApprovalRecorded') appended to workflow_events
   └─> If REJECTED: ApprovalDenied published, workflow paused until resubmit
   └─> If APPROVED and requiredApprovals met: auto-transitions to next stage ('approved')

3. Stage Timeout & Escalation (WorkflowTimeoutJob)
   └─> At ≥ 75% of stage timeout: sends Reminder notification to pending approvers
   └─> At ≥ 100% of stage timeout: sends Escalation notification to escalateTo roles and logs 'Escalated' event
```

## Frontend Architecture

### API Client Generation

TypeScript types are auto-generated from OpenAPI schema:

```bash
npm run api:gen  # Generates src/api/schema.d.ts
```

Uses `openapi-fetch` library and typed API modules (`src/api/workflowApi.ts`, `src/api/workflowHooks.ts`) for type-safe API calls.

### Component Organization

```
src/
├── pages/          # Page components (route-based)
│   ├── BoardPage.tsx
│   ├── WorkflowBoardPage.tsx
│   ├── MyDayPage.tsx
│   ├── NewFeaturePage.tsx
│   └── workitem/
├── features/       # Domain feature components
│   ├── workflow/   # WorkflowTimeline, WorkflowStatus, ApprovalModal, TemplateSelector, WorkflowBoardCard
│   ├── board/
│   ├── spec/
│   ├── review/
│   └── workshop/
├── components/     # Reusable UI primitives (ui/)
├── api/            # API clients, types, and React Query hooks
├── shared/         # Shared domain components
├── lib/            # Utilities
└── app/            # Router & providers
```

### State Management

- **Server State**: React Query (`@tanstack/react-query`) for API data
- **UI State**: Local React state with `useState`
- **Theme**: `next-themes` for dark/light mode
- **Navigation**: React Router v7/v8

### Styling

- **Framework**: Tailwind CSS v4
- **Components**: Base UI + custom Tailwind classes
- **Icons**: Lucide React
- **Animations**: Tailwind animations + tw-animate-css

## Integration Points

### REST API
- Base path: `/api` — backend directly on `http://localhost:8080`, or through the Vite proxy (`:5173`) / Nginx (`:8081`)
- Authentication: session cookie + CSRF header, see [API Reference](./06-api-reference.md#authentication)
- Documentation: `http://localhost:8080/swagger-ui.html`
- OpenAPI Schema: `http://localhost:8080/v3/api-docs`

### Database
- PostgreSQL with Flyway for schema versioning
- JDBC connection via Spring Data JPA
- Testcontainers for test database

### External Systems
- **Jira/Azure DevOps**: Bidirectional ticket sync via `TicketSystem` adapter and `WorkflowJiraSyncService` (currently against local tables)
- **GitLab/GitHub**: MR/PR creation via `CodeRepository` adapter (currently local tables)
- **Anthropic Claude**: LLM API via Spring AI

## Deployment Architecture

```
Local development:
- docker compose up -d db
- Backend via ./mvnw spring-boot:run, frontend via npm run dev (Vite proxy /api → :8080)

Docker Compose (docker-compose.yml):
- db        postgres:17-alpine, named volume postgres_data, healthcheck, port bound to 127.0.0.1
- backend   multi-stage image, non-root, port 8080 only inside the compose network,
            healthcheck on /actuator/health/readiness
- frontend  Nginx serving the SPA on host port 8081, proxies /api/ to the backend,
            blocks /actuator/ from outside

Public deployment (later):
- HTTPS termination in a reverse proxy in front of the frontend container
- Secrets (API key, DB credentials, bootstrap admin) via environment only
```

Details: [Operations](./08-operations.md).

## Performance Considerations

1. **Virtual Threads**: Enabled for better throughput (Java 21)
2. **Connection Pooling**: HikariCP (Spring default)
3. **N+1 Queries**: Use JPA fetch strategies (`@Fetch(FetchMode.JOIN)`)
4. **Caching**: React Query client-side caching
5. **Indexing**: Strategic indexes on `work_item_id`, stage transitions, and workflow tables
6. **Pagination**: Implement for large lists

## Security Considerations

1. **Authentication**: Spring Security with session login (Spring Session JDBC, `HttpOnly`, `SameSite=Lax` cookie); every `/api/**` route except `/api/auth/status|login|me` requires a session (`401` ProblemDetail otherwise)
2. **Identity**: The acting persona is always taken from the session (`CurrentPersona`); request bodies, query params and the former `X-Persona` header cannot override it
3. **Authorization**: `/api/admin/**` and non-health actuator endpoints require `ROLE_ADMIN`; approval rights follow `Persona.Role` in the workflow templates
4. **CSRF**: SPA pattern — readable `XSRF-TOKEN` cookie, echoed as `X-XSRF-TOKEN` header
5. **Passwords**: BCrypt hashes; login failures are indistinguishable (no account enumeration); password change ends other sessions
6. **Destructive operations**: `flyway.clean` is disabled
7. **Secrets**: `ANTHROPIC_API_KEY` and bootstrap admin only via environment variables
8. **Input Validation / SQL Injection / XSS**: `@Valid` on DTOs, parameterized JPA queries, React escaping
9. **Open**: inbound Jira sync endpoint is authenticated but not signed (relevant for Phase D webhooks); DB credentials are still fixed in `docker-compose.yml`

## Testing Strategy

### Unit Tests
- Domain objects and services
- Mock repositories
- Located in `src/test/java/` and `frontend/src/**/*.test.ts(x)`

### Integration Tests
- Use Testcontainers for real PostgreSQL
- Test cross-module interactions via events (`WorkflowIntegrationTest`, `ModularityTest`)
- Full Spring context without a profile, with a scripted test AI gateway
- Security tests: `AuthApiTest`, `AdminUserApiTest`, `WorkflowApprovalSpoofTest`
- Operations tests: `ProductionFlywayMigrationTest`, `AiConfigFailFastTest`, `ActuatorHealthTest`

### E2E Tests
- Playwright in `frontend/e2e/` (`audit.spec.ts`, API-mocked)
- Run against a running stack (default `http://localhost:8081`, override with `SPECLAB_URL`)
- Test complete workflows
- Accessibility checks with axe-core

---

Next: See **[Database Schema](./03-database-schema.md)** for data model details.
