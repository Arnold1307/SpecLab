# Architecture

## System Overview

SpecLab uses a **modular monolithic architecture** with clear separation of concerns. The application is organized around business capabilities (modules) rather than technical layers.

```
┌─────────────────────────────────────────────┐
│         Frontend (React + TypeScript)        │
│  Pages, Components, Hooks, OpenAPI Client  │
└──────────────────┬──────────────────────────┘
                   │ REST/JSON
┌──────────────────▼──────────────────────────┐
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
└──────────────────┬──────────────────────────┘
                   │ JDBC
┌──────────────────▼──────────────────────────┐
│   PostgreSQL Database (Flyway Migrations)   │
└─────────────────────────────────────────────┘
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
- `SpecSubmitted` — Spec moved to review
- `SpecApproved` — Spec approved by gate
- `ChangesRequested` — Reviewer requested modifications
- `StageChanged` — Work item transitioned to new stage
- `DecisionsChanged` — Decisions updated in workshop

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
- Domain events: Base events and shared event types
- Utilities: `JsonListConverter` for JSONB columns
- **Scope**: Used by all other modules

#### `persona`
- **Responsibility**: User/team member management
- **Key Entity**: `Persona` (id, name, role, avatar_color)
- **Operations**: List personas, get current persona, filter by role
- **Consumers**: All modules needing user context

#### `feature`
- **Responsibility**: Work items (features, incidents) and their lifecycle
- **Key Entity**: `WorkItem` (type, category, priority, stage, ticket_status)
- **Stages**: SPECIFICATION → DEVELOPMENT → QA → RELEASE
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
- **Responsibility**: Multi-stage approval gates for specs
- **Key Entities**: `ApprovalGate`, `GateDecision`
- **Gates**: Gate-1 (Requirements), Gate-2 (Design), Gate-3 (Readiness)
- **Operations**: Check gate status, approve/decline, track decisions
- **Status Transitions**: Automatic APPROVED when all gates pass
- **Dependencies**: Spec, Persona (approvers)

#### `acceptance`
- **Responsibility**: Acceptance testing workflows and test results
- **Key Entity**: `AcceptanceTest` (test_case, status, result)
- **Status**: NOT_STARTED → IN_PROGRESS → PASSED → FAILED
- **Operations**: Record test results, mark completion
- **Dependencies**: Feature (tests per work item), Release

#### `release`
- **Responsibility**: Release management and demo simulation
- **Key Entities**: `Release`, `ReleasePhase`
- **Phases**: PLANNING → DEVELOPMENT → QA → DEPLOYMENT
- **Operations**: Start release, run simulation, track phase transitions
- **Demo Mode**: Automatically progresses phases with demo data
- **Dependencies**: Feature (items in release), Approval (requires approval)

#### `archive`
- **Responsibility**: Historical archival of completed work items
- **Key Entity**: `ArchivedItem` (original_id, summary, archive_date)
- **Operations**: Archive work items, search archived items
- **Dependencies**: Feature (archives work items)

### Support Modules

#### `ai`
- **Responsibility**: LLM integration and AI operations
- **Implementations**: `AnthropicLlmGateway`, `ScriptedLlmGateway`, `AuditingLlmGateway`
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
- **Dependencies**: Feature (interfaces with external systems)

#### `overview`
- **Responsibility**: Dashboard and aggregate views
- **Views**:
  - `BoardController` — Kanban board by stage
  - `TimelineController` — Timeline view
  - `MyDayController` — Personalized dashboard
- **Data**: Read-only aggregates of other modules
- **Dependencies**: Feature, Spec, Review, Release

#### `demo`
- **Responsibility**: Demo data generation and reset functionality
- **Operations**: Populate demo data, reset database to initial state
- **Data**: Sample personas, work items, specs, reviews
- **Trigger**: Admin endpoint `/api/demo/reset`
- **Dependencies**: All modules (populates sample data)

## Data Flow Examples

### Creating a Specification

```
1. User creates WorkItem (feature module)
   └─> WorkItem created with stage SPECIFICATION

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
   └─> Review module receives event
   └─> Spec status → IN_REVIEW
```

### Approval Flow

```
1. Spec ready for approval
   └─> Approval gates checked (approval module)

2. Gate-1: Requirements review
   └─> RE approval required
   └─> Decision tracked

3. Gate-2: Design review
   └─> DEV approval required
   └─> Feedback incorporated

4. Gate-3: Readiness review
   └─> QA sign-off required

5. All gates APPROVED
   └─> WorkItem stage → DEVELOPMENT
   └─> Automatic state transition
```

## Frontend Architecture

### API Client Generation

TypeScript types are auto-generated from OpenAPI schema:

```bash
npm run api:gen  # Generates src/api/schema.d.ts
```

Uses `openapi-fetch` library for type-safe API calls:

```typescript
import { createClient } from 'openapi-fetch';
import type { paths } from '@/api/schema';

const client = createClient<paths>({ baseUrl: 'http://localhost:8080' });
const response = await client.GET('/api/personas');
```

### Component Organization

```
src/
├── pages/          # Page components (route-based)
│   ├── Persona/
│   ├── Features/
│   ├── Specifications/
│   └── Dashboard/
├── components/     # Reusable components
│   ├── Form/
│   ├── Dialog/
│   ├── Card/
│   └── Layout/
├── hooks/         # Custom React hooks
│   ├── usePersona
│   ├── useWorkItems
│   └── useFetch
├── lib/           # Utilities
│   ├── api.ts     # API helpers
│   ├── format.ts  # Formatting utilities
│   └── cn.ts      # Class merge utility
└── App.tsx        # Main app with routing
```

### State Management

- **Server State**: React Query (`@tanstack/react-query`) for API data
- **UI State**: Local React state with `useState`
- **Theme**: `next-themes` for dark/light mode
- **Navigation**: React Router v8

### Styling

- **Framework**: Tailwind CSS v4
- **Components**: Base UI + custom Tailwind classes
- **Icons**: Lucide React
- **Animations**: Tailwind animations + tw-animate-css

## Integration Points

### REST API
- Base URL: `http://localhost:8080`
- Documentation: `http://localhost:8080/swagger-ui.html`
- OpenAPI Schema: `http://localhost:8080/v3/api-docs`

### Database
- PostgreSQL with Flyway for schema versioning
- JDBC connection via Spring Data JPA
- Testcontainers for test database

### External Systems
- **Jira/Azure DevOps**: Ticket sync via `TicketSystem` adapter
- **GitLab/GitHub**: MR/PR creation via `CodeRepository` adapter
- **Anthropic Claude**: LLM API via Spring AI

## Deployment Architecture

```
Development (Local):
- Docker Compose with db, backend, frontend services
- Live reload with hot module replacement

Production:
- Multi-container deployment
- Reverse proxy/load balancer in front
- PostgreSQL managed database
- Environmental configuration via env vars
```

## Performance Considerations

1. **Virtual Threads**: Enabled for better throughput (Java 21)
2. **Connection Pooling**: HikariCP (Spring default)
3. **N+1 Queries**: Use JPA fetch strategies (`@Fetch(FetchMode.JOIN)`)
4. **Caching**: React Query client-side caching
5. **Indexing**: Strategic indexes on `work_item_id`, stage transitions
6. **Pagination**: Implement for large lists

## Security Considerations

1. **Input Validation**: `@Valid` on DTOs
2. **SQL Injection**: JPA prevents via parameterized queries
3. **XSS**: React escapes content by default
4. **CSRF**: Enable Spring Security (if needed)
5. **API Key**: `ANTHROPIC_API_KEY` via environment variables only
6. **Role-Based Access**: `Persona.Role` determines permissions

## Testing Strategy

### Unit Tests
- Domain objects and services
- Mock repositories
- Located in `src/test/java/`

### Integration Tests
- Use Testcontainers for real PostgreSQL
- Test cross-module interactions via events
- Full Spring context

### E2E Tests
- Playwright in `frontend/e2e/`
- Test complete workflows
- Accessibility checks with axe-core

---

Next: See **[Database Schema](./03-database-schema.md)** for data model details.
