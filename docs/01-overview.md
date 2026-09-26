# Overview

## Project Vision

**SpecLab** is an AI-powered specification management platform that streamlines the process of creating, reviewing, and approving software specifications. It combines human expertise with AI assistance to produce high-quality specifications more efficiently.

## What is SpecLab?

SpecLab is a full-stack web application that helps teams:

1. **Create Specifications** — Draft requirements with AI-powered question generation and clarification
2. **Collaborate** — Workshop sessions where teams discuss features with AI facilitation
3. **Review & Approve** — Structured review workflows with approval gates
4. **Track Changes** — Maintain specification versions and audit trails
5. **Release Management** — Control spec releases and track acceptance testing

### Key Features

- **AI-Assisted Specification Writing** — Claude API generates clarifying questions and complete spec drafts
- **Interactive Workshop Sessions** — AI facilitates structured discussions to resolve ambiguities
- **Multi-Stage Workflow** — Draft → In Review → Approval Gates → Release → Acceptance → Archive
- **Decision Tracking** — Captures decisions made during workshops for traceability
- **Role-Based Access** — Support for multiple personas (RE, DEV, QA, PO) with different responsibilities
- **Integration Adapters** — Connect to external systems (Jira, GitLab/GitHub, Wikis)
- **Audit Trail** — Complete history of transitions, approvals, and changes
- **Demo Mode** — Reset and re-populate data for testing and training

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
│   │   ├── shared/    # Common utilities, events, exceptions
│   │   ├── persona/   # User management
│   │   ├── feature/   # Work items and features
│   │   ├── spec/      # Specification documents
│   │   ├── workshop/  # AI-facilitated sessions
│   │   ├── review/    # Review workflows
│   │   ├── approval/  # Approval gates
│   │   ├── acceptance/# Acceptance testing
│   │   ├── release/   # Release management
│   │   ├── archive/   # Archived items
│   │   ├── ai/        # LLM integration (Claude)
│   │   ├── integration/ # External adapters
│   │   ├── overview/  # Dashboard views
│   │   └── demo/      # Demo data
│   └── pom.xml
├── frontend/          # React application
│   ├── src/
│   │   ├── components/
│   │   ├── pages/
│   │   ├── api/       # OpenAPI client (generated)
│   │   ├── hooks/
│   │   └── lib/
│   └── package.json
├── docs/              # This documentation
├── docker-compose.yml # Local development setup
├── CLAUDE.md          # AI assistant guidance
└── README.md          # Project readme
```

## Technology Stack

### Backend
- **Framework**: Spring Boot 4.1.1
- **Language**: Java 21
- **Module System**: Spring Modulith 2.1.1
- **ORM**: Spring Data JPA + Hibernate
- **Database**: PostgreSQL 17
- **Migrations**: Flyway 11
- **AI**: Spring AI 2.0.1 (Anthropic Claude integration)
- **Documentation**: SpringDoc OpenAPI 3.0.0

### Frontend
- **Framework**: React 19
- **Language**: TypeScript 5.8
- **Build Tool**: Vite 8.3
- **Routing**: React Router v8
- **Styling**: Tailwind CSS 4.3
- **State**: React Query v5
- **Components**: Base UI, shadcn-inspired
- **Icons**: Lucide React

### Infrastructure
- **Container**: Docker & Docker Compose
- **Database**: PostgreSQL 17 Alpine
- **Web Server**: Nginx (for frontend)
- **Testing**: JUnit 5, Testcontainers, Playwright

## Development Stages

The project is organized in development stages (Stufen):

- **Stufe 1** — Core application with basic workflows
- **Stufe 2** — Advanced workflows (Approval Gates, Acceptance Testing, Release Management)
- **Stufe 3+** — Future enhancements (Analytics, Advanced integrations, etc.)

## Next Steps

- See **[Architecture](./02-architecture.md)** for deep dive into system design
- See **[Development Guide](./04-development-guide.md)** to get started locally
- See **[Roadmap](./07-roadmap.md)** for planned features
