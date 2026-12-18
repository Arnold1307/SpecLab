# Overview

Contributor entry points: [README](../README.md) ·
[INTRODUCTION](../INTRODUCTION.md) ·
[architecture diagram](overview.svg) ·
[local UI screenshot](screenshots/ui.png) (Docker setup; see
[operations](08-operations.md) for bootstrap configuration).

## Project Vision

**SpecLab** is an AI-powered specification management platform that streamlines the process of creating, reviewing, and approving software specifications. It combines human expertise with AI assistance to produce high-quality specifications more efficiently.

## What is SpecLab?

SpecLab is a full-stack web application that helps teams:

1. **Create Specifications** — Draft requirements with AI-powered question generation and clarification
2. **Collaborate** — Workshop sessions where teams discuss features with AI facilitation
3. **Review & Approve** — Structured review workflows with configurable approval gates
4. **Track Changes** — Maintain specification versions and immutable workflow audit trails
5. **Release Management** — Control spec releases and track acceptance testing

### Key Features

- **AI-Assisted Specification Writing** — Claude API generates clarifying questions and complete spec drafts
- **Deterministic Spec Quality Checks** — quality report flags missing requirements or purpose/scope, untestable requirements, vague wording, uncovered decisions, open points, edge-case review and source coverage before review
- **Interactive Workshop Sessions** — AI facilitates structured discussions to resolve ambiguities
- **Template-Based Workflow Engine** — Configurable JSON workflow templates (`standard-approval`, `fast-track`, `security-review`, `urgent-hotfix`) with role-based approval gates, stage timeouts, and escalations
- **Multi-Stage Workflow** — Draft → In Review → Approval Gates → Release → Acceptance → Archive
- **Decision Tracking** — Captures decisions made during workshops for traceability
- **Accounts & Login** — Session-based login; every action is attributed to the logged-in account and its persona. Admins manage accounts
- **Role-Based Access** — Personas with roles (RE, DEV, QA, PO) determine approval responsibilities; the persona comes from the account and cannot be chosen by the client
- **Integration Adapters & Jira Sync** — Adapter seam for external systems (Jira, GitLab/GitHub, Wikis) with bidirectional ticket status synchronization; currently backed by local tables, a live Jira Cloud integration is planned (Stufe 3 Phase D)
- **Audit Trail** — Complete history of transitions, approvals, and workflow events
- **Operations** — Hardened Docker Compose stack, health probes, CI on every push/PR

## Business Goals

1. **Improve Spec Quality** — AI-assisted generation reduces ambiguities and gaps
2. **Reduce Cycle Time** — Automation speeds up spec creation and approval
3. **Increase Traceability** — Complete audit trail from conception to release
4. **Enable Collaboration** — Workshop mode facilitates team alignment
5. **Scale Efficiently** — Modular architecture supports growth and customization

## Target Users

- **Requirements Engineers** — Create and refine specifications
- **Developers** — Review specs and understand requirements
- **QA Engineers** — Validate spec completeness and acceptance criteria
- **Product Owners** — Oversee spec lifecycle and approve releases
- **Team Leads** — Monitor progress and manage workflows

## Architecture Philosophy

SpecLab follows these principles:

1. **Modularity** — Spring Modulith enforces module boundaries and explicit dependencies
2. **Event-Driven** — Loose coupling via domain events between modules
3. **Domain-Driven Design** — Rich domain models in the center, with application and infrastructure layers
4. **Type Safety** — Full-stack TypeScript (frontend) + Java (backend) for compile-time safety
5. **Testability** — Integration tests with Testcontainers, e2e with Playwright
6. **Clean Code** — Clear naming, focused classes, minimal coupling

## Project Structure

```
SpecLab/
├── backend/           # Spring Boot application
│   ├── src/main/java/de/acme/speclab/
│   │   ├── shared/      # Common utilities, events, exceptions
│   │   ├── persona/     # Personas (team members & roles)
│   │   ├── identity/    # Accounts, login, sessions, admin users
│   │   ├── feature/     # Work items and features
│   │   ├── spec/        # Specification documents
│   │   ├── workshop/    # AI-facilitated sessions
│   │   ├── review/      # Review workflows
│   │   ├── approval/    # Gate-1 approval tracking
│   │   ├── acceptance/  # Gate-2 acceptance testing
│   │   ├── release/     # Gate-3 release management & demo simulation
│   │   ├── workflow/    # Template-based workflow engine & board
│   │   ├── archive/     # Changelog & archived items
│   │   ├── ai/          # LLM integration (Claude)
│   │   ├── integration/ # External adapters (Jira, Git, Wiki)
│   │   ├── overview/    # Dashboard views
│   └── pom.xml
├── frontend/          # React application
│   ├── src/
│   │   ├── components/
│   │   ├── features/
│   │   ├── pages/
│   │   ├── api/         # OpenAPI client & workflow hooks
│   │   ├── shared/
│   │   └── lib/
│   └── package.json
├── docs/              # This documentation (plans/specs in docs/superpowers/)
├── .github/workflows/ # CI pipeline
├── docker-compose.yml # Full stack: db, backend, frontend (Nginx)
├── CLAUDE.md          # AI assistant guidance
└── README.md          # Project readme
```

## Technology Stack

### Backend
- **Framework**: Spring Boot 4.1.2
- **Language**: Java 21
- **Module System**: Spring Modulith 2.1.1
- **ORM**: Spring Data JPA + Hibernate
- **Database**: PostgreSQL 17
- **Migrations**: Flyway (version managed by Spring Boot)
- **AI**: Spring AI 2.0.2 + Anthropic Java Client 2.72.0
- **Product Version**: 0.1.1 (backend and frontend)
- **Security**: Spring Security, Spring Session JDBC (cookie sessions, CSRF)
- **Observability**: Spring Boot Actuator (liveness/readiness probes)
- **Documentation**: springdoc-openapi 3.2.0

### Frontend
- **Framework**: React 19
- **Language**: TypeScript 5.8
- **Build Tool**: Vite 8.3
- **Routing**: React Router v7/v8
- **Styling**: Tailwind CSS 4.3
- **State**: React Query v5
- **Components**: Base UI, shadcn-inspired
- **Icons**: Lucide React

### Infrastructure
- **Container**: Docker & Docker Compose
- **Database**: PostgreSQL 17 Alpine
- **Web Server**: Nginx (serves the frontend, proxies `/api/`)
- **CI**: GitHub Actions
- **Testing**: JUnit 5, Testcontainers, Playwright, Vitest

## Development Stages

The project is organized in development stages (Stufen):

- **Stufe 1** ✅ — Core application with basic workflows, workshop discovery, and spec generation
- **Stufe 2** ✅ — Advanced workflows (Template-Based Workflow Engine, Multi-Stage Approval Gates, Acceptance Testing, Release Simulation, Bidirectional Jira Sync)
- **Stufe 3** 🚧 — De-Prototyping: A) Identity & Security ✅, B) Frontend Truth ✅, C) Operations ✅, D) Real Jira Integration (open)
- **Stufe 4+** — Future enhancements (SSO/OIDC, Analytics, further integrations, etc.)

## Next Steps

- See **[Architecture](./02-architecture.md)** for deep dive into system design
- See **[Development Guide](./04-development-guide.md)** to get started locally
- See **[Roadmap](./07-roadmap.md)** for planned features
