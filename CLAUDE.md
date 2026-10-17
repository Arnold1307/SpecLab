# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**SpecLab** is a full-stack web application for managing software specifications with AI-powered features. The architecture uses Spring Modulith (modular monolith) for the backend and React/Vite for the frontend.

- **Backend**: Spring Boot 4.1.1 + Java 21, PostgreSQL, Spring AI (Anthropic Claude integration), Spring Security with session login (Spring Session JDBC), Actuator health probes
- **Frontend**: React 19 + TypeScript + Vite + Tailwind CSS
- **Container**: Docker Compose (PostgreSQL, backend, Nginx frontend as the only public entry point on port 8081)
- **CI**: GitHub Actions (`.github/workflows/ci.yml`) — backend `verify`, frontend lint/build/test, Docker build checks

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

# Run the application directly — demo profile (demo data, demo accounts, scripted AI, no API key needed)
./backend/mvnw spring-boot:run -Dspring-boot.run.profiles=demo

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
# Database only (for running backend/frontend locally)
docker compose up -d db

# Full stack, demo mode (http://localhost:8081)
SPRING_PROFILES_ACTIVE=demo docker compose up -d --build

# Full stack, production mode with Claude (http://localhost:8081)
ANTHROPIC_API_KEY=sk-ant-... docker compose up -d --build

# View logs
docker compose logs -f

# Stop all services (data is kept in the named volume postgres_data)
docker compose down

# Reset database (deletes the volume and all data) — required when switching between demo and production profile
docker compose down -v
```

Operations details (env vars, backups, probes, troubleshooting): `docs/08-operations.md`.

## Architecture Overview

### Backend Module Structure

The backend uses **Spring Modulith** for module-driven architecture. Each module represents a distinct business capability:

- **shared** — Common utilities, exceptions, domain events, and value objects (`Role`, `DomainRuleViolation`, `JsonListConverter`)
- **persona** — Personas (team members with role RE/DEV/QA/PO); the current persona is derived from the logged-in account (`CurrentPersona`)
- **identity** — Accounts (`app_users`), password hashing, login/logout, session handling (`SecurityConfig`), admin user management, bootstrap admin (`BootstrapAdminRunner`) and demo accounts (`DemoAccountSeeder`)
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
- **demo** — Demo status (`GET /api/demo/status`: AI mode + recent LLM calls) and demo reset (`POST /api/demo/reset`, only in profile `demo`, admin only)
- **ai** — AI/LLM integration layer using Spring AI with Anthropic Claude; `AiStatus` is the single source of truth for the AI mode
- **integration** — External system adapters (ticket system, wiki, code repository). Currently demo implementations backed by `demo_*` tables; a real Jira adapter is planned (Stufe 3 Phase D)

**Key architectural patterns:**
- **Event-driven**: Domain events (`WorkItemCreated`, `SpecSubmitted`, `SpecApproved`, `SpecReleased`, `ChangesRequested`, `StageChanged`, `DecisionsChanged`, `WorkflowStageChanged`, `ApprovalRequired`, `ApprovalDenied`) flow between modules
- **DDD**: Each module has domain, application, and infrastructure layers
- **Repository pattern**: JPA repositories for data access
- **Spring Data JPA**: ORM for PostgreSQL

### Frontend Structure

- **src/api** — OpenAPI-generated TypeScript client + typed workflow client & React Query hooks (`workflowApi.ts`, `workflowHooks.ts`, `workflowTypes.ts`)
- **src/components** — Reusable UI components (`src/components/ui/`)
- **src/features** — Feature-specific components (`workflow/`, `board/`, `spec/`, `review/`, `workshop/`, `approval/`, `acceptance/`, `release/`)
- **src/pages** — Page-level components (`LoginPage`, `BoardPage`, `WorkflowBoardPage`, `MyDayPage`, `NewFeaturePage`, `AdminUsersPage`, `DemoPage`, `workitem/*`)
- **src/app** — App shell, router and `PersonaProvider` (auth state from `GET /api/auth/me`; no persona selection on the client)
- **src/shared** — Shared UI building blocks (`PersonaAvatar`, `StagePath`, `QualityLight`, `EmptyState`)
- **src/lib** — Utilities and helper functions
- **Vite config** — Fast builds with React plugin and Tailwind CSS

### Database

- **PostgreSQL** — Production database
- **Flyway migrations** — two locations:
  - `db/migration/` — schema only, runs everywhere: `V1__schema.sql`, `V3__stufe2.sql`, `V4__create_workflow_tables.sql`, `V6__identity.sql` (accounts + Spring Session tables)
  - `db/demo/` — demo seeds, only in profile `demo` (`application-demo.yml`): `V2__demo_seed.sql`, `V5__demo_workflow_seed.sql`
  - Version numbers are shared across both locations — the next migration is `V7__...`
- **Spring Data JPA** — ORM with `@Entity` models in `domain/` packages

## AI Integration

The application integrates Anthropic's Claude API via Spring AI:

- **Provider**: Configured via `SPECLAB_AI_PROVIDER` (default: `anthropic`)
- **Model**: Claude Sonnet 5 (configurable in `application.yml`)
- **Prompts**: Template-based in `backend/src/main/resources/prompts/`
- **Scripted mode**: Prepared answers without API calls (`backend/src/main/resources/scripted/`), allowed **only in profile `demo`**
- **Fail fast**: Outside `demo`, a missing/empty `ANTHROPIC_API_KEY` or `SPECLAB_AI_PROVIDER=scripted` aborts startup
- **Tests**: The suite runs in the production profile with a scripted AI gateway bean (no real API calls)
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
  - `AuthApiTest`, `AdminUserApiTest`, `WorkflowApprovalSpoofTest`, `DemoResetSecurityTest`, `NoXPersonaHeaderLeftTest` — authentication & authorization
  - `ProductionFlywayMigrationTest`, `DemoFlywayMigrationTest` — seed separation between profiles
  - `AiConfigFailFastTest`, `ActuatorHealthTest`, `DockerComposeValidationTest` — operations
  - Test helpers: `DemoLogin`, `AsPersona` (log in as a persona in MockMvc tests)
  - `WorkflowIntegrationTest` — End-to-end lifecycle & Jira sync test suite for the workflow engine
  - Module-specific tests (e.g., `PersonaApiTest`, `WorkflowApiTest`, `DemoAdaptersTest`)

### E2E Tests

- **Framework**: Playwright
- **Configuration**: `frontend/playwright.config.ts`
- **Location**: `frontend/e2e/` (`stufe1.spec.ts`, `stufe2.spec.ts` — run `npm run e2e`)
- **Target**: a running stack in demo mode, default `http://localhost:8081` (override with `SPECLAB_URL`); tests log in with the demo accounts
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

1. Schema changes: create `backend/src/main/resources/db/migration/V<N>__description.sql`; demo data only: `db/demo/V<N>__description.sql` (numbering shared, next is `V7`)
2. Migrations run automatically on application start
3. Tests auto-apply migrations via Testcontainers

### Debugging

- **Backend logs**: Check application startup output (Spring logs)
- **Frontend**: `http://localhost:5173` (Vite dev server, proxies `/api` to `localhost:8080`) or `http://localhost:8081` (Docker Compose, Nginx)
- **Login**: demo profile → `lena` / `tom` / `sara` / `paul`, password `speclab-demo` (`lena` is admin); otherwise the bootstrap admin from `SPECLAB_BOOTSTRAP_ADMIN_*`
- **API exploration**: `http://localhost:8080/swagger-ui.html` or `/v3/api-docs` (backend run directly; in Compose the backend port is not published)
- **Health**: `/actuator/health/liveness` and `/actuator/health/readiness` (public); other actuator endpoints are admin-only
- **Database**: `localhost:5432` (bound to 127.0.0.1 in Compose), user `speclab`, password `speclab`

## Configuration

- **Backend config**: `backend/src/main/resources/application.yml`, demo overrides in `application-demo.yml` (profile `demo`)
- **Profiles**: no profile = production (schema only, Claude required, `flyway.clean` disabled); `demo` = demo seeds, demo accounts, scripted AI allowed, demo reset
- **Built-in workflow templates**: `backend/src/main/resources/workflows/*.json`
- **Frontend build**: `frontend/vite.config.ts`
- **Linting**: `frontend/.oxlintrc.json` (Oxlint rules)
- **Tailwind**: `frontend/tailwind.config.ts`

## Dependencies & Versions

- Java 21, Spring Boot 4.1.1, Spring Modulith 2.1.1
- PostgreSQL 17, Flyway 11
- React 19, TypeScript 5.8, Vite 8.3, Tailwind CSS 4.3
- Spring AI 2.0.1 (Anthropic integration)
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
