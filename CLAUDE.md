# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**SpecLab** is a full-stack web application for managing software specifications with AI-powered features. The architecture uses Spring Modulith (modular monolith) for the backend and React/Vite for the frontend.

- **Backend**: Spring Boot 4.1.1 + Java 21, PostgreSQL, Spring AI (Anthropic Claude integration)
- **Frontend**: React 19 + TypeScript + Vite + Tailwind CSS
- **Container**: Docker Compose for local development with PostgreSQL, backend, and frontend services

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

# Run the application directly
./backend/mvnw spring-boot:run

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
# Start full stack (PostgreSQL + backend + frontend)
docker-compose up -d

# View logs
docker-compose logs -f

# Stop all services
docker-compose down

# Reset database (cleans all data)
docker-compose down -v
```

## Architecture Overview

### Backend Module Structure

The backend uses **Spring Modulith** for module-driven architecture. Each module represents a distinct business capability:

- **shared** — Common utilities, exceptions, domain events, and value objects (`Role`, `DomainRuleViolation`, `JsonListConverter`)
- **persona** — User persona/team member management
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
- **demo** — Demo data generation and reset functionality
- **ai** — AI/LLM integration layer using Spring AI with Anthropic Claude
- **integration** — External system adapters (ticket system, wiki, code repository)

**Key architectural patterns:**
- **Event-driven**: Domain events (`WorkItemCreated`, `SpecSubmitted`, `SpecApproved`, `SpecReleased`, `ChangesRequested`, `StageChanged`, `DecisionsChanged`, `WorkflowStageChanged`, `ApprovalRequired`, `ApprovalDenied`) flow between modules
- **DDD**: Each module has domain, application, and infrastructure layers
- **Repository pattern**: JPA repositories for data access
- **Spring Data JPA**: ORM for PostgreSQL

### Frontend Structure

- **src/api** — OpenAPI-generated TypeScript client + typed workflow client & React Query hooks (`workflowApi.ts`, `workflowHooks.ts`, `workflowTypes.ts`)
- **src/components** — Reusable UI components (`src/components/ui/`)
- **src/features** — Feature-specific components (`workflow/`, `board/`, `spec/`, `review/`, `workshop/`, `approval/`, `acceptance/`, `release/`)
- **src/pages** — Page-level components (`BoardPage`, `WorkflowBoardPage`, `MyDayPage`, `NewFeaturePage`, `DemoPage`, `workitem/*`)
- **src/shared** — Shared UI building blocks (`PersonaAvatar`, `StagePath`, `QualityLight`, `EmptyState`)
- **src/lib** — Utilities and helper functions
- **Vite config** — Fast builds with React plugin and Tailwind CSS

### Database

- **PostgreSQL** — Production database
- **Flyway migrations** — Version-controlled schema in `backend/src/main/resources/db/migration/` (`V1__schema.sql` through `V5__demo_workflow_seed.sql`)
- **Spring Data JPA** — ORM with `@Entity` models in `domain/` packages

## AI Integration

The application integrates Anthropic's Claude API via Spring AI:

- **Provider**: Configured via `SPECLAB_AI_PROVIDER` (default: `anthropic`)
- **Model**: Claude Sonnet 5 (configurable in `application.yml`)
- **Prompts**: Template-based in `backend/src/main/resources/prompts/`
- **Scripted mode**: For testing without API calls (config in `backend/src/main/resources/scripted/`)
- **Environment**: Requires `ANTHROPIC_API_KEY` for production (can be mocked in tests)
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
  - `WorkflowIntegrationTest` — End-to-end lifecycle & Jira sync test suite for the workflow engine
  - Module-specific tests (e.g., `PersonaApiTest`, `WorkflowApiTest`, `DemoAdaptersTest`)

### E2E Tests

- **Framework**: Playwright
- **Configuration**: `frontend/playwright.config.ts`
- **Location**: `frontend/e2e/` (`stufe1.spec.ts`, `stufe2.spec.ts` — run `npm run e2e`)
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

1. Create migration file in `backend/src/main/resources/db/migration/V<N>__description.sql`
2. Run `./backend/mvnw flyway:migrate` to apply
3. Tests auto-apply migrations via Testcontainers

### Debugging

- **Backend logs**: Check application startup output (Spring logs)
- **Frontend dev server**: Runs on `http://localhost:8081` (docker-compose) or `http://localhost:5173` (dev mode)
- **API exploration**: Visit `http://localhost:8080/swagger-ui.html` or read schema at `/v3/api-docs`
- **Database**: Connect via `localhost:5432`, user `speclab`, password `speclab` (docker-compose only)

## Configuration

- **Backend config**: `backend/src/main/resources/application.yml`
- **Built-in workflow templates**: `backend/src/main/resources/workflows/*.json`
- **Frontend build**: `frontend/vite.config.ts`
- **Linting**: `frontend/.oxlintrc.json` (Oxlint rules)
- **Tailwind**: `frontend/tailwind.config.ts`

## Dependencies & Versions

- Java 21, Spring Boot 4.1.1, Spring Modulith 2.1.1
- PostgreSQL 17, Flyway 11
- React 19, TypeScript 5.8, Vite 8.3, Tailwind CSS 4.3
- Spring AI 2.0.1 (Anthropic integration)
- Testcontainers for PostgreSQL, Playwright for e2e

## Notes for Future Development

- The application uses virtual threads (enabled in `application.yml` — `spring.threads.virtual.enabled: true`)
- Async methods marked `@Async` require `@EnableAsync` on the main class (already enabled)
- Scheduled jobs (`@Scheduled`) such as `WorkflowTimeoutJob` are enabled via `speclab.workflow.timeout-job.enabled`
- Spring Modulith enforces module boundaries — use application events for cross-module communication
- OpenAPI/Swagger docs are auto-generated; update `@Operation` and `@Parameter` annotations for custom documentation
