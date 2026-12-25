# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Agents and Skills

Use the project agents in `.claude/agents/` for spec design, bounded backend and frontend implementation, and independent review. Invoke the matching skills in `.claude/skills/` when shaping a design, implementing a spec, changing a Spring Modulith module, building a React feature, or verifying a change. Three more skills cover schema changes (`flyway-migration`), domain events and webhooks (`domain-event-webhook`), and AI calls (`llm-purpose`); the read-only agent `security-reviewer` looks for authorization and approval gaps. The skills provide project-specific checklists; this file remains the source of shared project rules.

## Project Overview

**SpecLab** is a full-stack web application for managing software specifications with AI-powered features. The architecture uses Spring Modulith (modular monolith) for the backend and React/Vite for the frontend.

- **Backend**: Spring Boot 4.2.1 + Java 25, PostgreSQL, Spring AI (Anthropic Claude integration), Spring Security with session login (Spring Session JDBC), Actuator health probes
- **Frontend**: React 19 + TypeScript + Vite + Tailwind CSS
- **Container**: Docker Compose (PostgreSQL, backend, Nginx frontend as the only public entry point on port 8081)
- **CI**: GitHub Actions (`.github/workflows/ci.yml`) — backend `verify` + `maven-security` (with vendored `sdlc-contracts` in `backend/libs/maven-repo`, verified by `.github/scripts/check-contracts-vendored.sh`), frontend lint/build/test, Playwright e2e against the built frontend (`vite preview`, API-mocked), Docker build checks

## Build & Development Commands

### Backend (Maven)

```bash
# Build the project
./backend/mvnw clean package

# Run tests
./backend/mvnw test

# Run a single test class or method
./backend/mvnw test -Dtest=ClassName
./backend/mvnw test -Dtest=ClassName#methodName

# Lint (part of build process)
./backend/mvnw verify

# Run in production mode (requires ANTHROPIC_API_KEY, otherwise startup fails)
ANTHROPIC_API_KEY=sk-ant-... ./backend/mvnw spring-boot:run

# Generate Spring Modulith documentation
./backend/mvnw org.springframework.modulith:spring-modulith-maven-plugin:document
```

### Frontend (npm)

```bash
# Install dependencies
cd frontend && npm install

# Development server with HMR
npm run dev

# Production build
npm run build

# Lint with Oxlint
npm run lint

# Run unit tests (Vitest)
npm run test

# Run e2e tests (Playwright)
npm run e2e

# Generate TypeScript types from OpenAPI schema (backend must be running)
npm run api:gen
```

### Docker & Database

```bash
# One-time: create the .env with DB credentials (git-ignored; compose fails fast without them)
cp .env.example .env

# Database only (for running backend/frontend locally)
docker compose up -d db

# Full stack, production mode with Claude (http://localhost:8081)
ANTHROPIC_API_KEY=sk-ant-... docker compose up -d --build

# View logs
docker compose logs -f

# Stop all services (data is kept in the named volume postgres_data)
docker compose down

# Reset database (deletes the volume and all data) — required after schema changes that break the Flyway history
docker compose down -v
```

Operations details (env vars, backups, probes, troubleshooting): `docs/08-operations.md`.

## Architecture Overview

### Backend Module Structure

The backend uses **Spring Modulith** for module-driven architecture. Each module represents a distinct business capability:

- **shared** — Common utilities, exceptions, domain events, and value objects (`Role`, `DomainRuleViolation`, `JsonListConverter`)
- **persona** — Personas (team members with role RE/DEV/QA/PO); the current persona is derived from the logged-in account (`CurrentPersona`)
- **identity** — Accounts (`app_users`), password hashing, login/logout, session handling (`SecurityConfig`), admin user management, bootstrap admin (`BootstrapAdminRunner`)
- **feature** — Feature and work item tracking
- **workshop** — Workshop/collaborative work sessions
- **spec** — Specification documents and state management
- **review** — Spec review workflows
- **approval** — Gate-1 approval workflows and decision tracking
- **acceptance** — Gate-2 acceptance testing workflows
- **release** — Gate-3 release management and demo simulation
- **workflow** — Template-based workflow state machine (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`), multi-stage approval gates, timeout escalation, notifications, and bidirectional Jira status synchronization
- **archive** — Changelog tracking and historical archival
- **overview** — Dashboard/board views (Kanban board, timeline, my day)
- **ai** — AI/LLM integration layer using Spring AI with Anthropic Claude; `AiStatus` is the single source of truth for the AI mode
- **retro** — Spec retro: reads the work item trail and proposes knowledge entries (LLM purpose `RETRO`)
- **integration** — External system adapters (ticket system, wiki, code repository). Jira (`JiraTicketSystem`, `JiraClient`, `JiraPoller`) is selected by `SPECLAB_JIRA_ENABLED`; local fallbacks (`LocalTicketAdapter`, `LocalWikiAdapter`, `LocalRepoAdapter`) are backed by `local_*` tables. A live check against a real Jira sandbox is still open (Stufe 3 Phase D)
- **project** — Projects, memberships, project roles (PO/BA/RE/DEV/QA/VIEWER) and IdP group mappings (`ProjectAccess`, `ProjectRole`)
- **access** — Work item access checks (`WorkItemAccessService`) combining project roles and API token scopes
- **knowledge** — Project knowledge base (kinds, proposals with propose → accept/reject lifecycle); other modules use only `KnowledgeContext`
- **audit** — Hash-chained `audit_log` (`AuditEvent`, `AuditTrail`), verify/export
- **retention** — Scheduled retention job (`RetentionJob`): prunes old LLM prompts and pseudonymizes departed personas
- **settings** — Connection values edited in the app (AI, Jira); secrets are encrypted at rest and admin-only
- **webhook** — Outgoing signed webhooks for domain events (`webhook_subscription`, `webhook_delivery`, V33): enqueued in the event's transaction, delivered by `WebhookRelay` with retry/backoff, HMAC-SHA256 signature (`X-Speclab-Signature`), redirects not followed, https and no internal targets (`WebhookUrlPolicy`). Admin API `/api/admin/webhooks`

**Key architectural patterns:**
- **Event-driven**: Domain events (`WorkItemCreated`, `SpecSubmitted`, `SpecApproved`, `SpecReleased`, `ChangesRequested`, `StageChanged`, `DecisionsChanged`, `WorkflowStageChanged`, `ApprovalRequired`, `ApprovalDenied`) flow between modules
- **DDD**: Each module has domain, application, and infrastructure layers
- **Repository pattern**: JPA repositories for data access
- **Spring Data JPA**: ORM for PostgreSQL

### Frontend Structure

- **src/api** — OpenAPI-generated TypeScript client + typed workflow client & React Query hooks (`workflowApi.ts`, `workflowHooks.ts`, `workflowTypes.ts`)
- **src/components** — Reusable UI components (`src/components/ui/`)
- **src/features** — Feature-specific components (`workflow/`, `board/`, `spec/`, `review/`, `workshop/`, `approval/`, `acceptance/`, `release/`)
- **src/pages** — Page-level components (`LoginPage`, `BoardPage`, `WorkflowBoardPage`, `MyDayPage`, `NewFeaturePage`, `AdminUsersPage`, `workitem/*`)
- **src/app** — App shell, router and `PersonaProvider` (auth state from `GET /api/auth/me`; no persona selection on the client)
- **src/shared** — Shared UI building blocks (`PersonaAvatar`, `StagePath`, `QualityLight`, `EmptyState`)
- **src/lib** — Utilities and helper functions
- **Vite config** — Fast builds with React plugin and Tailwind CSS

### Database

- **PostgreSQL** — Production database
- **Flyway migrations** — two locations:
  - `db/migration/` — schema only, runs everywhere: `V1__schema.sql`, `V3__stufe2.sql`, `V4__create_workflow_tables.sql`, `V6__identity.sql` (accounts + Spring Session tables)
  - Test fixtures are not part of the application: `backend/src/test/resources/db/fixtures/` (`V2__seed.sql`, `V5__workflow_seed.sql`, `V29__reviewer_seed.sql`), added to the Flyway locations of the test suite in `backend/pom.xml`
  - Version numbers are shared across all locations — the next migration is `V39__...` (latest in `db/migration`: `V38__stage_labels.sql`; `V29` exists only as a test fixture, so production has no V29)
- **Spring Data JPA** — ORM with `@Entity` models in `domain/` packages

## AI Integration

The application integrates Anthropic's Claude API via Spring AI:

- **Provider**: Configured via `SPECLAB_AI_PROVIDER` (default: `anthropic`)
- **Model**: Claude Sonnet 5 (configurable in `application.yml`)
- **Prompts**: Template-based in `backend/src/main/resources/prompts/`
- **Test double**: `ScriptedLlmGateway` (test sources, prepared answers from `backend/src/test/resources/scripted/`) replaces the real gateway in tests; the application has no scripted mode
- **Fail fast**: Provider `anthropic` requires a non-empty `ANTHROPIC_API_KEY`; provider `gateway` (company-mcp, `SPECLAB_AI_GATEWAY_*`, used in Compose/production) requires base URL, token and tenant UUID. Any other provider value aborts startup (`AiConfig`)
- **Tests**: The suite runs without a profile, with a scripted test gateway bean (no real API calls)
- **Timeout settings**: Question responses (30s), spec generation (120s) configurable in `application.yml`

## Testing

### Unit & Integration Tests

- **Framework**: JUnit 5, Spring Boot Test
- **Database**: Testcontainers with PostgreSQL (automatic for `@DataJpaTest`, `@SpringBootTest`)
- **Location**: `backend/src/test/java/`
- **Key test classes**:
  - `ApplicationStartsTest` — Smoke test that app starts
  - `SchemaTest` & `WorkflowSchemaTest` — Database schema validation
  - `ModularityTest` — Spring Modulith compliance checks
  - `AuthApiTest`, `AdminUserApiTest`, `WorkflowApprovalSpoofTest`, `NoXPersonaHeaderLeftTest` — authentication & authorization
  - `ProductionFlywayMigrationTest` — schema without seed data
  - `AiConfigFailFastTest`, `ActuatorHealthTest`, `DockerComposeValidationTest` — operations
  - Test helpers: `AsPersona` (log in as a persona in MockMvc tests)
  - `WorkflowIntegrationTest` — End-to-end lifecycle & Jira sync test suite for the workflow engine
  - Module-specific tests (e.g., `PersonaApiTest`, `WorkflowApiTest`, `LocalAdaptersTest`)

### E2E Tests

- **Framework**: Playwright
- **Configuration**: `frontend/playwright.config.ts`
- **Location**: `frontend/e2e/` (`audit.spec.ts`, `spec-plan.spec.ts`, `retro.spec.ts` — all API-mocked via `page.route('**/api/**')`, run `npm run e2e`)
- **Target**: a served frontend, default `http://localhost:8081` (override with `SPECLAB_URL`). CI serves the production build via `vite preview` on 8081; locally any served frontend works because the API is mocked (e.g. `npm run dev` + `SPECLAB_URL=http://localhost:5173`)
- **Accessibility**: Includes axe-core checks via `@axe-core/playwright`

## Common Development Workflows

### Adding a new feature or module

1. Create domain entities in `backend/src/main/java/de/acme/speclab/<module>/domain/`
2. Create JPA repository in `infrastructure/`
3. Create service/application logic in `application/`
4. Expose REST endpoints in `api/` (auto-documented via `@RestController` and SpringDoc)
5. Update OpenAPI types in frontend: run backend, then `npm run api:gen`
6. Build frontend components using generated types

### Modifying database schema

1. Schema changes: create `backend/src/main/resources/db/migration/V<N>__description.sql` (next free number: `V39`)
2. Migrations run automatically on application start
3. Tests auto-apply migrations via Testcontainers

### Debugging

- **Backend logs**: Check application startup output (Spring logs)
- **Frontend**: `http://localhost:5173` (Vite dev server, proxies `/api` to `localhost:8080`) or `http://localhost:8081` (Docker Compose, Nginx)
- **Login**: the bootstrap admin from `SPECLAB_BOOTSTRAP_ADMIN_*` (created on the first start while no account exists)
- **API exploration**: `http://localhost:8080/swagger-ui.html` or `/v3/api-docs` (backend run directly; in Compose the backend port is not published)
- **Health**: `/actuator/health/liveness` and `/actuator/health/readiness` (public); other actuator endpoints are admin-only
- **Database**: `localhost:5432` (bound to 127.0.0.1 in Compose); user and password come from the `.env` (`SPECLAB_DB_USER` / `SPECLAB_DB_PASSWORD`, template `.env.example`)

## Configuration

- **Environment**: compose requires `SPECLAB_DB_USER` and `SPECLAB_DB_PASSWORD` (from `.env`, template in `.env.example`); `application.yml` reads the same variables; the user and database name default to `speclab`, the password has no default (startup fails without `SPECLAB_DB_PASSWORD`)
- **Backend config**: `backend/src/main/resources/application.yml`
- **Profiles**: no profile is used. Schema only, Claude required, `flyway.clean` disabled
- **Built-in workflow templates**: `backend/src/main/resources/workflows/*.json`
- **Frontend build**: `frontend/vite.config.ts`
- **Linting**: `frontend/.oxlintrc.json` (Oxlint rules)
- **Tailwind**: `frontend/tailwind.config.ts`

## Dependencies & Versions

- Java 25, Spring Boot 4.2.1, Spring Modulith 2.2.0
- PostgreSQL 17, Flyway 13.15 (`flyway.version` in `backend/pom.xml`)
- React 19, TypeScript 5.9 (pinned: TypeScript 6 and 7 report 77 type errors in `frontend/src`), Vite 8.4, Tailwind CSS 4.3
- Spring AI 2.1.1 (Anthropic integration)
- Spring Security + Spring Session JDBC, Spring Boot Actuator
- Testcontainers for PostgreSQL, Playwright for e2e

## Notes for Future Development

- The application uses virtual threads (enabled in `application.yml` — `spring.threads.virtual.enabled: true`)
- Async methods marked `@Async` require `@EnableAsync` on the main class (already enabled)
- Scheduled jobs (`@Scheduled`) such as `WorkflowTimeoutJob` are enabled via `speclab.workflow.timeout-job.enabled`
- Spring Modulith enforces module boundaries — use application events for cross-module communication
- Never take the acting persona from request bodies, query params or headers — always use `CurrentPersona` (session). `WorkflowApprovalSpoofTest` and `NoXPersonaHeaderLeftTest` guard this
- Unsafe requests need the CSRF header `X-XSRF-TOKEN` (value of the `XSRF-TOKEN` cookie); the frontend `apiFetch` client handles this
- Implementation plans and design specs live in `docs/superpowers/plans/` and `docs/superpowers/specs/`
- OpenAPI/Swagger docs are auto-generated; update `@Operation` and `@Parameter` annotations for custom documentation
- Open items from the SDLC project overview are in `TODO.md`. The shared Markdown `factory-spec/v1` export and structural validation are implemented. Validation is local only (`StructuralFactorySpecValidator`); the former optional Pontix validator was removed on 2026-12-12; current import models accept only goal, non-goals, and acceptance criteria; ticket-plan persistence exists (`V20__sdlc_welle5.sql`, `TicketCreationService`). ACTOR import checks are not a SpecLab item (WS-25 T11, ACTOR).
